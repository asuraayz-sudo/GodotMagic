#include "editor_mobile_bridge.h"

#ifdef ANDROID_ENABLED

#include "core/config/engine.h"
#include "core/config/project_settings.h"
#include "core/crypto/crypto_core.h"
#include "core/io/config_file.h"
#include "core/io/dir_access.h"
#include "core/io/file_access.h"
#include "core/io/image.h"
#include "core/io/json.h"
#include "core/io/resource_loader.h"
#include "core/io/resource_saver.h"
#include "core/math/aabb.h"
#include "core/math/basis.h"
#include "core/math/math_funcs.h"
#include "core/math/plane.h"
#include "core/math/projection.h"
#include "core/math/quaternion.h"
#include "core/math/transform_2d.h"
#include "core/math/transform_3d.h"
#include "core/object/callable_mp.h"
#include "core/object/class_db.h"
#include "core/object/script_language.h"
#include "core/variant/variant_parser.h"
#include "core/variant/variant_utility.h"
#include "editor/debugger/editor_debugger_node.h"
#include "editor/debugger/script_editor_debugger.h"
#include "editor/docks/editor_dock.h"
#include "editor/docks/scene_tree_dock.h"
#include "editor/editor_data.h"
#include "editor/editor_interface.h"
#include "editor/editor_log.h"
#include "editor/editor_main_screen.h"
#include "editor/editor_node.h"
#include "editor/editor_undo_redo_manager.h"
#include "editor/file_system/editor_file_system.h"
#include "editor/gui/editor_bottom_panel.h"
#include "editor/gui/editor_title_bar.h"
#include "editor/scene/3d/node_3d_editor_plugin.h"
#include "editor/scene/canvas_item_editor_plugin.h"
#include "editor/scene/editor_scene_tabs.h"
#include "editor/script/script_editor_plugin.h"
#include "editor/settings/editor_settings.h"
#include "editor/themes/editor_scale.h"
#include "scene/2d/animated_sprite_2d.h"
#include "scene/2d/sprite_2d.h"
#include "scene/2d/tile_map_layer.h"
#include "scene/3d/sprite_3d.h"
#include "scene/3d/visual_instance_3d.h"
#include "scene/animation/animation_blend_space_1d.h"
#include "scene/animation/animation_blend_space_2d.h"
#include "scene/animation/animation_blend_tree.h"
#include "scene/animation/animation_node_state_machine.h"
#include "scene/animation/animation_player.h"
#include "scene/animation/animation_tree.h"
#include "scene/gui/button.h"
#include "scene/gui/check_box.h"
#include "scene/gui/check_button.h"
#include "scene/gui/item_list.h"
#include "scene/gui/line_edit.h"
#include "scene/gui/range.h"
#include "scene/gui/spin_box.h"
#include "scene/gui/texture_rect.h"
#include "scene/gui/tree.h"
#include "scene/gui/dialogs.h"
#include "scene/gui/menu_button.h"
#include "scene/gui/option_button.h"
#include "scene/gui/panel_container.h"
#include "scene/gui/popup.h"
#include "scene/gui/popup_menu.h"
#include "scene/main/scene_tree.h"
#include "scene/main/window.h"
#include "scene/resources/2d/tile_set.h"
#include "scene/resources/animation.h"
#include "scene/resources/atlas_texture.h"
#include "scene/resources/material.h"
#include "scene/resources/packed_scene.h"
#include "scene/resources/shader.h"
#include "scene/resources/sprite_frames.h"
#include "scene/resources/texture.h"
#include "scene/resources/theme.h"
#include "servers/audio/audio_server.h"

static const int MAX_TREE_NODES = 1500;
static const char *SETTING_BETTER_2D = "godot_magic/editor/better_2d_editor";
static const char *SETTING_OLD_NATIVE_2D = "godot_magic/editor/use_native_2d_editor";

static void _hide(Control *p_control) {
	if (p_control && p_control->is_visible()) {
		p_control->hide();
	}
}

static String _id_of(const Object *p_object) {
	return itos((int64_t)(uint64_t)p_object->get_instance_id());
}

static Object *_object_from(const String &p_id) {
	return ObjectDB::get_instance(ObjectID((uint64_t)p_id.to_int()));
}

static Node *_find_node(const String &p_id) {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Node *node = Object::cast_to<Node>(_object_from(p_id));
	if (!root || !node || (node != root && !root->is_ancestor_of(node))) {
		return nullptr;
	}
	return node;
}

static Node *_selected_node() {
	List<Node *> selection = EditorNode::get_singleton()->get_editor_selection()->get_full_selected_node_list();
	return selection.is_empty() ? nullptr : selection.front()->get();
}

static void _select_node(Node *p_node) {
	EditorSelection *selection = EditorNode::get_singleton()->get_editor_selection();
	selection->clear();
	if (p_node) {
		selection->add_node(p_node);
		EditorNode::get_singleton()->edit_node(p_node);
	}
	selection->update();
}

static void _collect_tree(Node *p_root, Node *p_node, int p_depth, const List<Node *> &p_selection, Array &r_nodes) {
	if (r_nodes.size() >= MAX_TREE_NODES) {
		return;
	}
	Dictionary item;
	item["id"] = _id_of(p_node);
	item["name"] = String(p_node->get_name());
	item["type"] = p_node->get_class();
	item["depth"] = p_depth;
	item["selected"] = p_selection.find(p_node) != nullptr;
	item["script"] = !p_node->get_script().is_null();
	item["instance"] = p_node != p_root && !p_node->get_scene_file_path().is_empty();
	item["unique"] = p_node->is_unique_name_in_owner();
	bool has_visible = false;
	const Variant visible = p_node->get(SNAME("visible"), &has_visible);
	item["visible"] = has_visible ? (bool(visible) ? 1 : 0) : -1;
	r_nodes.push_back(item);
	for (int i = 0; i < p_node->get_child_count(); i++) {
		Node *child = p_node->get_child(i);
		if (child->get_owner() == p_root) {
			_collect_tree(p_root, child, p_depth + 1, p_selection, r_nodes);
		}
	}
}

static bool _parse_variant(const String &p_text, Variant &r_value) {
	VariantParser::StreamString stream;
	stream.s = p_text;
	String error;
	int line = 0;
	return VariantParser::parse(&stream, r_value, error, line) == OK;
}

static bool _class_matches(const StringName &p_class, const String &p_hint) {
	for (const String &item : p_hint.split(",", false)) {
		const String name = item.strip_edges();
		if (!name.begins_with("-") && ClassDB::is_parent_class(p_class, name)) {
			return true;
		}
	}
	return false;
}

static void _collect_files(EditorFileSystemDirectory *p_dir, const String &p_hint, Array &r_files) {
	if (!p_dir || r_files.size() >= 500) {
		return;
	}
	for (int i = 0; i < p_dir->get_file_count(); i++) {
		if (_class_matches(p_dir->get_file_type(i), p_hint)) {
			r_files.push_back(p_dir->get_file_path(i));
		}
	}
	for (int i = 0; i < p_dir->get_subdir_count(); i++) {
		_collect_files(p_dir->get_subdir(i), p_hint, r_files);
	}
}

static void _collect_class_nodes(Node *p_node, const String &p_class, Vector<Node *> &r_nodes) {
	if (!p_node || r_nodes.size() >= 2000) {
		return;
	}
	if (p_node->is_class(p_class)) {
		r_nodes.push_back(p_node);
	}
	for (int i = 0; i < p_node->get_child_count(); i++) {
		_collect_class_nodes(p_node->get_child(i), p_class, r_nodes);
	}
}

static void _collect_all_nodes(Node *p_node, Vector<Node *> &r_nodes) {
	if (!p_node || r_nodes.size() >= 2000) {
		return;
	}
	r_nodes.push_back(p_node);
	for (int i = 0; i < p_node->get_child_count(); i++) {
		_collect_all_nodes(p_node->get_child(i), r_nodes);
	}
}

static String _variant_text(const Variant &p_value) {
	String text;
	VariantWriter::write_to_string(p_value, text);
	return text;
}

static bool _is_text_path(const String &p_path) {
	static const char *extensions[] = {
		"gd", "gdshader", "shader", "shaderinc", "tscn", "tres", "cfg", "godot",
		"txt", "md", "json", "csv", "xml", "html", "css", "yml", "yaml", "ini",
	};
	const String ext = p_path.get_extension().to_lower();
	for (const char *extension : extensions) {
		if (ext == extension) {
			return true;
		}
	}
	return false;
}

// Classifica o dock para a interface Compose escolher a tela certa.
static String _dock_kind(const String &p_class) {
	if (p_class.contains("FileSystem")) {
		return "files";
	}
	if (p_class.contains("SceneTree")) {
		return "scene";
	}
	if (p_class.contains("Inspector")) {
		return "inspector";
	}
	if (p_class.contains("History")) {
		return "history";
	}
	if (p_class.contains("Signals")) {
		return "signals";
	}
	if (p_class.contains("Groups")) {
		return "groups";
	}
	if (p_class.contains("Import")) {
		return "import";
	}
	if (p_class.contains("EditorLog")) {
		return "output";
	}
	if (p_class.contains("Debugger")) {
		return "debugger";
	}
	if (p_class.contains("Audio")) {
		return "audio";
	}
	if (p_class.contains("Animation")) {
		return "animation";
	}
	if (p_class.contains("TileSet")) {
		return "tileset";
	}
	if (p_class.contains("TileMap")) {
		return "tilemap";
	}
	if (p_class.contains("MeshLibrary")) {
		return "mesh_library";
	}
	if (p_class.contains("ResourcePreloader")) {
		return "preloader";
	}
	if (p_class.contains("Theme")) {
		return "theme";
	}
	if (p_class.contains("SpriteFrames")) {
		return "spriteframes";
	}
	if (p_class.contains("Shader")) {
		return "shader";
	}
	if (p_class.contains("FindInFiles")) {
		return "search";
	}
	if (p_class.contains("GridMap")) {
		return "gridmap";
	}
	if (p_class.contains("Replication")) {
		return "replication";
	}
	if (p_class.contains("OpenXR")) {
		return "openxr";
	}
	return "other";
}

static void _collect_docks(Node *p_node, Array &r_docks) {
	EditorDock *dock = Object::cast_to<EditorDock>(p_node);
	if (dock) {
		Dictionary item;
		item["id"] = _id_of(dock);
		item["title"] = dock->get_display_title().is_empty() ? String(dock->get_name()) : dock->get_display_title();
		item["icon"] = String(dock->get_icon_name());
		item["kind"] = _dock_kind(dock->get_class());
		r_docks.push_back(item);
		return;
	}
	for (int i = 0; i < p_node->get_child_count(true); i++) {
		_collect_docks(p_node->get_child(i, true), r_docks);
	}
}

void EditorMobileBridge::_emit_event(const Dictionary &p_event) {
	host->call("publishEvent", JSON::stringify(p_event));
}

String EditorMobileBridge::_icon_key(const Ref<Texture2D> &p_icon, bool p_force) {
	if (p_icon.is_null()) {
		return String();
	}
	const uint64_t id = (uint64_t)p_icon->get_instance_id();
	const String key = itos((int64_t)id);
	if (sent_icons.has(id) && !p_force) {
		return key;
	}
	Ref<Image> image = p_icon->get_image();
	if (image.is_null() || image->is_empty()) {
		return String();
	}
	image = image->duplicate();
	if (image->is_compressed() && image->decompress() != OK) {
		return String();
	}
	if (image->get_width() > 64 || image->get_height() > 64) {
		image->resize(64, 64);
	}
	const Vector<uint8_t> png = image->save_png_to_buffer();
	if (png.is_empty()) {
		return String();
	}
	sent_icons.insert(id);
	Dictionary event;
	event["type"] = "icon";
	event["key"] = key;
	event["png"] = CryptoCore::b64_encode_str(png.ptr(), png.size());
	_emit_event(event);
	return key;
}

Control *EditorMobileBridge::_toolbar_root() const {
	// O primeiro filho de cada editor visual é a barra de ferramentas de desktop.
	const String screen = EditorNode::get_editor_main_screen()->get_selected_plugin() ? EditorNode::get_editor_main_screen()->get_selected_plugin()->get_plugin_name() : String();
	if (screen == "2D" && CanvasItemEditor::get_singleton()) {
		return Object::cast_to<Control>(CanvasItemEditor::get_singleton()->get_child(0));
	}
	if (screen == "3D" && Node3DEditor::get_singleton()) {
		return Object::cast_to<Control>(Node3DEditor::get_singleton()->get_child(0));
	}
	return nullptr;
}

void EditorMobileBridge::_collect_toolbar(Node *p_node, Array &r_items) {
	for (int i = 0; i < p_node->get_child_count(); i++) {
		Control *control = Object::cast_to<Control>(p_node->get_child(i));
		// is_visible() olha só a própria marcação, então a barra escondida não interfere.
		if (!control || !control->is_visible()) {
			continue;
		}
		Button *button = Object::cast_to<Button>(control);
		if (!button) {
			_collect_toolbar(control, r_items);
			continue;
		}
		String label = button->get_tooltip_text().get_slice("\n", 0);
		if (label.is_empty()) {
			label = button->get_text();
		}
		if (label.is_empty()) {
			label = button->get_accessibility_name();
		}
		Dictionary item;
		item["id"] = _id_of(button);
		item["label"] = label;
		item["text"] = button->get_text();
		item["icon"] = _icon_key(button->get_button_icon());
		item["pressed"] = button->is_toggle_mode() && button->is_pressed();
		item["disabled"] = button->is_disabled();
		item["menu"] = Object::cast_to<MenuButton>(button) != nullptr || Object::cast_to<OptionButton>(button) != nullptr;
		r_items.push_back(item);
	}
}

// Identificadores: "main/<menu>[/indice...]" ou "button/<id>[/indice...]".
PopupMenu *EditorMobileBridge::_resolve_menu(const String &p_id, Button **r_owner) const {
	const Vector<String> parts = p_id.split("/");
	if (parts.size() < 2) {
		return nullptr;
	}
	EditorNode *editor = EditorNode::get_singleton();
	PopupMenu *menu = nullptr;
	if (parts[0] == "main") {
		if (parts[1] == "scene") {
			menu = editor->file_menu;
		} else if (parts[1] == "project") {
			menu = editor->project_menu;
		} else if (parts[1] == "debug") {
			menu = editor->debug_menu;
		} else if (parts[1] == "editor") {
			menu = editor->settings_menu;
		} else if (parts[1] == "help") {
			menu = editor->help_menu;
		}
		if (menu) {
			menu->emit_signal(SNAME("about_to_popup"));
		}
	} else if (parts[0] == "button") {
		Object *object = _object_from(parts[1]);
		MenuButton *menu_button = Object::cast_to<MenuButton>(object);
		OptionButton *option_button = Object::cast_to<OptionButton>(object);
		if (menu_button) {
			menu_button->emit_signal(SNAME("about_to_popup"));
			menu = menu_button->get_popup();
		} else if (option_button) {
			menu = option_button->get_popup();
		}
		if (r_owner) {
			*r_owner = Object::cast_to<Button>(object);
		}
		if (menu) {
			menu->emit_signal(SNAME("about_to_popup"));
		}
	}
	for (int i = 2; menu && i < parts.size(); i++) {
		const int index = parts[i].to_int();
		if (index < 0 || index >= menu->get_item_count()) {
			return nullptr;
		}
		menu = menu->get_item_submenu_node(index);
		if (menu) {
			menu->emit_signal(SNAME("about_to_popup"));
		}
	}
	return menu;
}

void EditorMobileBridge::_send_menu(const String &p_id) {
	PopupMenu *menu = _resolve_menu(p_id, nullptr);
	Array items;
	for (int i = 0; menu && i < menu->get_item_count(); i++) {
		Dictionary item;
		item["index"] = i;
		item["text"] = menu->atr(menu->get_item_text(i));
		item["separator"] = menu->is_item_separator(i);
		item["disabled"] = menu->is_item_disabled(i);
		item["checkable"] = menu->is_item_checkable(i) || menu->is_item_radio_checkable(i);
		item["checked"] = menu->is_item_checked(i);
		item["submenu"] = menu->get_item_submenu_node(i) != nullptr;
		item["icon"] = _icon_key(menu->get_item_icon(i));
		items.push_back(item);
	}
	Dictionary event;
	event["type"] = "menu";
	event["id"] = p_id;
	event["items"] = items;
	_emit_event(event);
	if (menu) {
		menu->emit_signal(SNAME("popup_hide"));
	}
}

Object *EditorMobileBridge::_inspected_object() {
	Node *selected = _selected_node();
	if (!selected) {
		inspect_path.clear();
		return nullptr;
	}
	if (selected->get_instance_id() != inspect_node) {
		inspect_node = selected->get_instance_id();
		inspect_path.clear();
	}
	Object *object = selected;
	for (int i = 0; i < inspect_path.size(); i++) {
		Ref<Resource> resource = object->get(StringName(inspect_path[i]));
		if (resource.is_null()) {
			inspect_path.resize(i);
			break;
		}
		object = resource.ptr();
	}
	return object;
}

Array EditorMobileBridge::_build_properties(Object *p_object) {
	Array properties;
	List<PropertyInfo> list;
	p_object->get_property_list(&list);
	for (const PropertyInfo &info : list) {
		Dictionary item;
		item["name"] = String(info.name);
		if (info.usage & PROPERTY_USAGE_CATEGORY) {
			item["kind"] = "category";
			properties.push_back(item);
			continue;
		}
		if (info.usage & (PROPERTY_USAGE_GROUP | PROPERTY_USAGE_SUBGROUP)) {
			item["kind"] = "group";
			properties.push_back(item);
			continue;
		}
		if (!(info.usage & PROPERTY_USAGE_EDITOR)) {
			continue;
		}
		const Variant value = p_object->get(info.name);
		const String hint = info.hint_string;
		String kind = "raw";
		String text;
		String options;
		Array components;
		switch (info.type) {
			case Variant::BOOL:
				kind = "bool";
				text = value.operator String();
				break;
			case Variant::INT:
			case Variant::FLOAT:
				kind = info.type == Variant::INT ? "int" : "float";
				if (info.hint == PROPERTY_HINT_ENUM) {
					kind = "enum";
				} else if (info.hint == PROPERTY_HINT_FLAGS) {
					kind = "flags";
				}
				text = value.operator String();
				options = hint;
				break;
			case Variant::STRING:
			case Variant::STRING_NAME:
				kind = info.hint == PROPERTY_HINT_MULTILINE_TEXT ? "multiline" : (info.hint == PROPERTY_HINT_ENUM ? "enum_text" : "string");
				text = value.operator String();
				options = info.hint == PROPERTY_HINT_ENUM ? hint : String();
				break;
			case Variant::NODE_PATH:
				kind = "nodepath";
				text = value.operator String();
				break;
			case Variant::COLOR:
				kind = "color";
				text = "#" + Color(value).to_html();
				break;
			case Variant::VECTOR2:
			case Variant::VECTOR2I:
			case Variant::VECTOR3:
			case Variant::VECTOR3I:
			case Variant::VECTOR4:
			case Variant::VECTOR4I:
			case Variant::RECT2:
			case Variant::RECT2I:
			case Variant::QUATERNION: {
				kind = "vector";
				VariantWriter::write_to_string(value, text);
				const int start = text.find_char('(');
				const int end = text.rfind(")");
				if (start >= 0 && end > start) {
					for (const String &part : text.substr(start + 1, end - start - 1).split(",")) {
						components.push_back(part.strip_edges());
					}
				}
			} break;
			case Variant::OBJECT: {
				if (info.hint == PROPERTY_HINT_NODE_TYPE) {
					kind = "noderef";
					Node *node = Object::cast_to<Node>(value.get_validated_object());
					text = node ? String(node->get_name()) : String();
					options = hint;
					break;
				}
				kind = "resource";
				Ref<Resource> resource = value;
				if (resource.is_valid()) {
					const String path = resource->get_path();
					text = path.is_resource_file() ? path : resource->get_class();
				}
				options = info.hint == PROPERTY_HINT_RESOURCE_TYPE ? hint : String("Resource");
			} break;
			default:
				VariantWriter::write_to_string(value, text);
				break;
		}
		// Valores enormes (malhas, mapas de blocos) ficam para o inspetor original.
		if (text.length() > 4000) {
			continue;
		}
		bool has_default = false;
		const Variant fallback = ClassDB::class_get_default_property_value(p_object->get_class_name(), info.name, &has_default);
		item["kind"] = kind;
		item["type"] = Variant::get_type_name(info.type);
		item["value"] = text;
		item["options"] = options;
		item["components"] = components;
		item["readonly"] = bool(info.usage & PROPERTY_USAGE_READ_ONLY);
		item["changed"] = has_default && fallback != value;
		properties.push_back(item);
	}
	return properties;
}

void EditorMobileBridge::_assign_property(const StringName &p_property, const Variant &p_value) {
	Object *object = _inspected_object();
	if (!object) {
		return;
	}
	bool valid = false;
	const Variant old_value = object->get(p_property, &valid);
	if (!valid) {
		return;
	}
	EditorUndoRedoManager *undo_redo = EditorUndoRedoManager::get_singleton();
	undo_redo->create_action("Alterar propriedade");
	undo_redo->add_do_property(object, p_property, p_value);
	undo_redo->add_undo_property(object, p_property, old_value);
	undo_redo->commit_action();
}

static bool _variant_is_finite(const Variant &p_value) {
	switch (p_value.get_type()) {
		case Variant::FLOAT:
			return Math::is_finite(double(p_value));
		case Variant::VECTOR2: {
			const Vector2 v = p_value;
			return Math::is_finite(v.x) && Math::is_finite(v.y);
		}
		case Variant::VECTOR2I:
			return true;
		case Variant::VECTOR3: {
			const Vector3 v = p_value;
			return Math::is_finite(v.x) && Math::is_finite(v.y) && Math::is_finite(v.z);
		}
		case Variant::VECTOR3I:
			return true;
		case Variant::VECTOR4: {
			const Vector4 v = p_value;
			return Math::is_finite(v.x) && Math::is_finite(v.y) && Math::is_finite(v.z) && Math::is_finite(v.w);
		}
		case Variant::VECTOR4I:
			return true;
		case Variant::COLOR: {
			const Color c = p_value;
			return Math::is_finite(c.r) && Math::is_finite(c.g) && Math::is_finite(c.b) && Math::is_finite(c.a);
		}
		case Variant::RECT2: {
			const Rect2 r = p_value;
			return Math::is_finite(r.position.x) && Math::is_finite(r.position.y) && Math::is_finite(r.size.x) && Math::is_finite(r.size.y);
		}
		case Variant::QUATERNION: {
			const Quaternion q = p_value;
			return Math::is_finite(q.x) && Math::is_finite(q.y) && Math::is_finite(q.z) && Math::is_finite(q.w);
		}
		case Variant::PLANE: {
			const Plane pl = p_value;
			return Math::is_finite(pl.normal.x) && Math::is_finite(pl.normal.y) && Math::is_finite(pl.normal.z) && Math::is_finite(pl.d);
		}
		case Variant::AABB: {
			const AABB box = p_value;
			return Math::is_finite(box.position.x) && Math::is_finite(box.position.y) && Math::is_finite(box.position.z) && Math::is_finite(box.size.x) && Math::is_finite(box.size.y) && Math::is_finite(box.size.z);
		}
		case Variant::BASIS: {
			const Basis b = p_value;
			for (int i = 0; i < 3; i++) {
				for (int j = 0; j < 3; j++) {
					if (!Math::is_finite(b.rows[i][j])) {
						return false;
					}
				}
			}
			return true;
		}
		case Variant::TRANSFORM2D: {
			const Transform2D t = p_value;
			for (int i = 0; i < 3; i++) {
				for (int j = 0; j < 2; j++) {
					if (!Math::is_finite(t.columns[i][j])) {
						return false;
					}
				}
			}
			return true;
		}
		case Variant::TRANSFORM3D: {
			const Transform3D t = p_value;
			return _variant_is_finite(t.basis) && Math::is_finite(t.origin.x) && Math::is_finite(t.origin.y) && Math::is_finite(t.origin.z);
		}
		case Variant::PROJECTION: {
			const Projection p = p_value;
			for (int i = 0; i < 4; i++) {
				for (int j = 0; j < 4; j++) {
					if (!Math::is_finite(p.columns[i][j])) {
						return false;
					}
				}
			}
			return true;
		}
		default:
			return true;
	}
}

void EditorMobileBridge::_set_property(const StringName &p_property, const String &p_text) {
	Dictionary result;
	result["type"] = "property_result";
	result["path"] = String(p_property);
	Object *object = _inspected_object();
	if (!object) {
		result["ok"] = false;
		result["message"] = "Nenhum nó ou recurso selecionado.";
		_emit_event(result);
		return;
	}
	List<PropertyInfo> list;
	object->get_property_list(&list);
	for (const PropertyInfo &info : list) {
		if (info.name != p_property || !(info.usage & PROPERTY_USAGE_EDITOR)) {
			continue;
		}
		const String text = p_text.strip_edges();
		Variant value;
		String error;
		switch (info.type) {
			case Variant::BOOL:
				value = text == "true" || text == "1";
				break;
			case Variant::INT:
				if (!text.is_valid_int()) {
					error = "Valor inteiro inválido.";
					break;
				}
				value = text.to_int();
				break;
			case Variant::FLOAT: {
				if (!text.is_valid_float()) {
					error = "Valor numérico inválido.";
					break;
				}
				const double number = text.to_float();
				if (!Math::is_finite(number)) {
					error = "O valor precisa ser um número finito.";
					break;
				}
				value = number;
			} break;
			case Variant::STRING:
				value = p_text;
				break;
			case Variant::STRING_NAME:
				value = StringName(p_text);
				break;
			case Variant::NODE_PATH:
				value = NodePath(p_text);
				break;
			case Variant::COLOR:
				if (!Color::html_is_valid(text)) {
					error = "Cor inválida. Use #rrggbb ou #rrggbbaa.";
					break;
				}
				value = Color::html(text);
				break;
			default:
				if (!_parse_variant(text, value)) {
					error = "Formato de valor inválido.";
					break;
				}
				if (info.type != Variant::NIL && !Variant::can_convert_strict(value.get_type(), info.type)) {
					error = String("Tipo incompatível: esperado ") + Variant::get_type_name(info.type) + ".";
					break;
				}
				if (!_variant_is_finite(value)) {
					error = "O valor contém componentes infinitos ou inválidos.";
					break;
				}
				break;
		}
		if (!error.is_empty()) {
			result["ok"] = false;
			result["message"] = error;
			_emit_event(result);
			return;
		}
		_assign_property(p_property, value);
		result["ok"] = true;
		result["message"] = String();
		result["value"] = _variant_text(value);
		_emit_event(result);
		return;
	}
	result["ok"] = false;
	result["message"] = "Propriedade não editável.";
	_emit_event(result);
}

Window *EditorMobileBridge::_top_dialog() const {
	const TypedArray<Window> windows = get_tree()->get_root()->get_embedded_subwindows();
	for (int i = windows.size() - 1; i >= 0; i--) {
		Window *window = Object::cast_to<Window>(windows[i]);
		if (!window || !window->is_visible()) {
			continue;
		}
		// Menus e dicas continuam como pop-ups pequenos sobre a vista.
		if (Object::cast_to<AcceptDialog>(window) || !Object::cast_to<Popup>(window)) {
			return window;
		}
	}
	return nullptr;
}

void EditorMobileBridge::_fit_dialog(Window *p_window) {
	const Size2i screen = get_tree()->get_root()->get_visible_rect().size;
	const int title = 40 * EDSCALE;
	const Size2i limit(screen.x - 8, screen.y - title - 8);
	if (limit.x <= 0 || limit.y <= 0) {
		return;
	}
	const Size2i size = p_window->get_size().min(limit);
	const Point2i position = p_window->get_position();
	if (size != p_window->get_size() || position.x < 0 || position.y < title || position.x + size.x > screen.x || position.y + size.y > screen.y) {
		p_window->set_size(size);
		p_window->set_position(Point2i(MAX(0, (screen.x - size.x) / 2), title + MAX(0, (screen.y - title - size.y) / 2)));
	}
}

void EditorMobileBridge::_open_panel(const String &p_id) {
	_close_panel();
	EditorDock *dock = Object::cast_to<EditorDock>(_object_from(p_id));
	if (!dock || !dock->get_parent()) {
		return;
	}
	if (!overlay) {
		overlay = memnew(PanelContainer);
		EditorNode::get_singleton()->get_gui_base()->add_child(overlay);
		overlay->set_anchors_and_offsets_preset(Control::PRESET_FULL_RECT);
	}
	Node *parent = dock->get_parent();
	panel_dock = dock->get_instance_id();
	panel_parent = parent->get_instance_id();
	panel_index = dock->get_index(false);
	panel_was_visible = dock->is_visible();
	panel_title = dock->get_display_title().is_empty() ? String(dock->get_name()) : dock->get_display_title();
	parent->remove_child(dock);
	overlay->add_child(dock);
	overlay->show();
	overlay->move_to_front();
	dock->show();
}

void EditorMobileBridge::_close_panel() {
	EditorDock *dock = Object::cast_to<EditorDock>(ObjectDB::get_instance(panel_dock));
	Node *parent = Object::cast_to<Node>(ObjectDB::get_instance(panel_parent));
	panel_dock = ObjectID();
	panel_title = String();
	if (overlay) {
		overlay->hide();
	}
	if (!dock || !parent || dock->get_parent() != overlay) {
		return;
	}
	overlay->remove_child(dock);
	parent->add_child(dock);
	parent->move_child(dock, MIN(panel_index, parent->get_child_count(false) - 1));
	dock->set_visible(panel_was_visible);
}

void EditorMobileBridge::_send_history() {
	EditorUndoRedoManager *manager = EditorUndoRedoManager::get_singleton();
	const int history_id = EditorNode::get_editor_data().get_current_edited_scene_history_id();
	const EditorUndoRedoManager::History &history = manager->get_or_create_history(history_id);
	Array items;
	for (const EditorUndoRedoManager::Action &action : history.undo_stack) {
		Dictionary item;
		item["name"] = action.action_name;
		item["redo"] = false;
		item["global"] = action.history_id == EditorUndoRedoManager::GLOBAL_HISTORY;
		items.push_back(item);
	}
	for (const EditorUndoRedoManager::Action &action : history.redo_stack) {
		Dictionary item;
		item["name"] = action.action_name;
		item["redo"] = true;
		item["global"] = action.history_id == EditorUndoRedoManager::GLOBAL_HISTORY;
		items.push_back(item);
	}
	Dictionary event;
	event["type"] = "history";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_groups() {
	Node *node = _selected_node();
	Array items;
	if (node) {
		List<Node::GroupInfo> groups;
		node->get_groups(&groups);
		for (const Node::GroupInfo &group : groups) {
			items.push_back(String(group.name));
		}
	}
	Dictionary event;
	event["type"] = "groups";
	event["node"] = node ? String(node->get_name()) : String();
	event["has_node"] = node != nullptr;
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_signals() {
	Node *node = _selected_node();
	Array items;
	if (node) {
		List<MethodInfo> signals;
		node->get_signal_list(&signals);
		for (const MethodInfo &signal : signals) {
			List<Object::Connection> connections;
			node->get_signal_connection_list(signal.name, &connections);
			Array links;
			for (const Object::Connection &connection : connections) {
				links.push_back(connection.callable.operator String());
			}
			Dictionary item;
			item["name"] = String(signal.name);
			item["links"] = links;
			items.push_back(item);
		}
	}
	Dictionary event;
	event["type"] = "signals";
	event["node"] = node ? String(node->get_name()) : String();
	event["has_node"] = node != nullptr;
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_output() {
	EditorLog *log = EditorNode::get_log();
	Array items;
	if (log) {
		const int count = log->get_message_count();
		const int start = MAX(0, count - 400);
		for (int i = start; i < count; i++) {
			Dictionary item;
			item["text"] = log->get_message_text(i);
			item["type"] = log->get_message_type(i);
			items.push_back(item);
		}
	}
	Dictionary event;
	event["type"] = "output";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_audio() {
	AudioServer *server = AudioServer::get_singleton();
	Array items;
	if (server) {
		const int count = server->get_bus_count();
		for (int i = 0; i < count; i++) {
			Dictionary item;
			item["index"] = i;
			item["name"] = server->get_bus_name(i);
			item["volume"] = server->get_bus_volume_db(i);
			item["mute"] = server->is_bus_mute(i);
			item["solo"] = server->is_bus_solo(i);
			items.push_back(item);
		}
	}
	Dictionary event;
	event["type"] = "audio";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_imports() {
	Array items;
	_collect_files(EditorFileSystem::get_singleton()->get_filesystem(), "Resource", items);
	Vector<String> paths;
	for (int i = 0; i < items.size(); i++) {
		paths.push_back(items[i]);
	}
	paths.sort();
	Array sorted;
	for (const String &path : paths) {
		sorted.push_back(path);
	}
	Dictionary event;
	event["type"] = "imports";
	event["items"] = sorted;
	_emit_event(event);
}

void EditorMobileBridge::_send_import_info(const String &p_path) {
	Array params;
	String importer;
	Ref<ConfigFile> config;
	config.instantiate();
	if (config->load(p_path + ".import") == OK) {
		importer = String(config->get_value("remap", "importer", ""));
		if (config->has_section("params")) {
			for (const String &key : config->get_section_keys("params")) {
				Dictionary item;
				item["name"] = key;
				item["value"] = String(config->get_value("params", key));
				params.push_back(item);
			}
		}
	}
	Dictionary event;
	event["type"] = "import_info";
	event["path"] = p_path;
	event["importer"] = importer;
	event["items"] = params;
	_emit_event(event);
}

static String _control_options(Control *p_control) {
	PackedStringArray parts;
	if (OptionButton *option = Object::cast_to<OptionButton>(p_control)) {
		for (int i = 0; i < option->get_item_count(); i++) {
			parts.push_back(itos(i) + ":" + option->get_item_text(i));
		}
	} else if (ItemList *list = Object::cast_to<ItemList>(p_control)) {
		for (int i = 0; i < list->get_item_count(); i++) {
			parts.push_back(itos(i) + ":" + list->get_item_text(i));
		}
	} else if (Tree *tree = Object::cast_to<Tree>(p_control)) {
		TreeItem *root = tree->get_root();
		TreeItem *item = root ? root->get_first_child() : nullptr;
		int index = 0;
		while (item && index < 200) {
			parts.push_back(itos(index) + ":" + item->get_text(0));
			item = item->get_next();
			index++;
		}
	}
	String joined;
	for (int i = 0; i < parts.size(); i++) {
		if (i > 0) {
			joined += ",";
		}
		joined += parts[i];
	}
	return joined;
}

void EditorMobileBridge::_collect_dock_buttons(Node *p_node, Array &r_items) {
	for (int i = 0; i < p_node->get_child_count(); i++) {
		Control *control = Object::cast_to<Control>(p_node->get_child(i));
		if (!control || !control->is_visible_in_tree()) {
			continue;
		}
		if (r_items.size() >= 200) {
			return;
		}
		String kind;
		String value;
		String options;
		String icon;
		bool pressed = false;
		bool disabled = false;
		bool menu = false;
		if (OptionButton *option = Object::cast_to<OptionButton>(control)) {
			kind = "choice";
			value = itos(option->get_selected());
			options = _control_options(control);
			disabled = option->is_disabled();
		} else if (MenuButton *menu_button = Object::cast_to<MenuButton>(control)) {
			kind = "menu";
			menu = true;
			disabled = menu_button->is_disabled();
		} else if (CheckBox *check = Object::cast_to<CheckBox>(control)) {
			kind = "bool";
			value = check->is_pressed() ? "true" : "false";
			pressed = check->is_pressed();
			disabled = check->is_disabled();
		} else if (CheckButton *check = Object::cast_to<CheckButton>(control)) {
			kind = "bool";
			value = check->is_pressed() ? "true" : "false";
			pressed = check->is_pressed();
			disabled = check->is_disabled();
		} else if (Button *button = Object::cast_to<Button>(control)) {
			kind = "button";
			pressed = button->is_toggle_mode() && button->is_pressed();
			disabled = button->is_disabled();
			icon = _icon_key(button->get_button_icon());
		} else if (SpinBox *spin = Object::cast_to<SpinBox>(control)) {
			kind = "number";
			value = String::num(spin->get_value());
			disabled = !spin->is_editable();
		} else if (Range *range = Object::cast_to<Range>(control)) {
			kind = "number";
			value = String::num(range->get_value());
		} else if (LineEdit *line = Object::cast_to<LineEdit>(control)) {
			kind = "text";
			value = line->get_text();
			disabled = line->is_editable() == false;
		} else if (ItemList *list = Object::cast_to<ItemList>(control)) {
			kind = "list";
			options = _control_options(control);
			Vector<int> selected = list->get_selected_items();
			if (!selected.is_empty()) {
				value = itos(selected[0]);
			}
		} else if (Tree *tree = Object::cast_to<Tree>(control)) {
			kind = "list";
			options = _control_options(control);
			TreeItem *item = tree->get_selected();
			TreeItem *root = tree->get_root();
			if (item && root) {
				int index = 0;
				for (TreeItem *current = root->get_first_child(); current; current = current->get_next(), index++) {
					if (current == item) {
						value = itos(index);
						break;
					}
				}
			}
		} else {
			_collect_dock_buttons(control, r_items);
			continue;
		}
		String label = control->get_tooltip_text().get_slice("\n", 0);
		if (label.is_empty() && Object::cast_to<Button>(control)) {
			label = Object::cast_to<Button>(control)->get_text();
		}
		if (label.is_empty() && Object::cast_to<LineEdit>(control)) {
			label = Object::cast_to<LineEdit>(control)->get_placeholder();
		}
		if (label.is_empty()) {
			label = control->get_accessibility_name();
		}
		if (label.is_empty()) {
			label = String(control->get_name());
		}
		if (label.is_empty()) {
			continue;
		}
		Dictionary item;
		item["id"] = _id_of(control);
		item["label"] = label;
		item["text"] = Object::cast_to<Button>(control) ? Object::cast_to<Button>(control)->get_text() : value;
		item["icon"] = icon;
		item["pressed"] = pressed;
		item["disabled"] = disabled;
		item["menu"] = menu;
		item["kind"] = kind;
		item["value"] = value;
		item["options"] = options;
		r_items.push_back(item);
	}
}

void EditorMobileBridge::_send_dock_generic(const String &p_id) {
	EditorDock *dock = Object::cast_to<EditorDock>(_object_from(p_id));
	Array buttons;
	if (dock) {
		_collect_dock_buttons(dock, buttons);
	}
	Dictionary event;
	event["type"] = "dock_generic";
	event["id"] = p_id;
	event["title"] = dock ? (dock->get_display_title().is_empty() ? String(dock->get_name()) : dock->get_display_title()) : String();
	event["items"] = buttons;
	_emit_event(event);
}

static Ref<AnimationNode> _resolve_animation_graph(AnimationTree *p_tree, const Array &p_path) {
	Ref<AnimationNode> node = p_tree->get_root_animation_node();
	for (int i = 0; i < p_path.size(); i++) {
		if (node.is_null()) {
			return node;
		}
		const StringName key = String(p_path[i]);
		if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(node.ptr())) {
			node = state_machine->get_node(key);
		} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(node.ptr())) {
			node = blend_tree->get_node(key);
		} else {
			return Ref<AnimationNode>();
		}
	}
	return node;
}

static Array _animation_graph_allowed_types(bool p_state_machine) {
	Array types;
	if (p_state_machine) {
		types.push_back("AnimationNodeStateMachine");
		types.push_back("AnimationNodeBlendTree");
		types.push_back("AnimationNodeBlendSpace1D");
		types.push_back("AnimationNodeBlendSpace2D");
	} else {
		static const char *blend_types[] = {
			"AnimationNodeAnimation",
			"AnimationNodeOneShot",
			"AnimationNodeAdd2",
			"AnimationNodeAdd3",
			"AnimationNodeBlend2",
			"AnimationNodeBlend3",
			"AnimationNodeSub2",
			"AnimationNodeTimeSeek",
			"AnimationNodeTimeScale",
			"AnimationNodeTransition",
			"AnimationNodeBlendTree",
			"AnimationNodeBlendSpace1D",
			"AnimationNodeBlendSpace2D",
			"AnimationNodeStateMachine",
		};
		for (const char *type : blend_types) {
			types.push_back(String(type));
		}
	}
	return types;
}

static Array _animation_graph_path_from_command(const Dictionary &p_command) {
	Array path;
	const String raw = p_command.get("graph_path", "");
	if (!raw.is_empty()) {
		const Vector<String> parts = raw.split("\n");
		for (int i = 0; i < parts.size(); i++) {
			path.push_back(parts[i]);
		}
	}
	return path;
}

static void _fill_animation_tree_info(AnimationTree *p_tree, Dictionary &r_item) {
	Ref<AnimationRootNode> root_node = p_tree->get_root_animation_node();
	r_item["root_type"] = root_node.is_valid() ? root_node->get_class() : String();
	r_item["root_caption"] = root_node.is_valid() ? root_node->get_caption() : String();
	r_item["is_state_machine"] = false;
	r_item["is_blend_tree"] = false;
	r_item["current_state"] = String();
	r_item["fading_from"] = String();
	r_item["travel_path"] = Array();
	r_item["state_playing"] = false;
	r_item["state_end"] = false;
	r_item["state_position"] = 0.0;
	r_item["state_length"] = 0.0;
	r_item["advance_expression_base_node"] = String(p_tree->get_advance_expression_base_node());
	Array states;
	Array transitions;
	Array tree_nodes;

	if (root_node.is_valid()) {
		AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(root_node.ptr());
		if (state_machine) {
			r_item["is_state_machine"] = true;
			for (const StringName &state_name : state_machine->get_node_list()) {
				Ref<AnimationNode> state_node = state_machine->get_node(state_name);
				Dictionary entry;
				entry["name"] = String(state_name);
				entry["type"] = state_node.is_valid() ? state_node->get_class() : String();
				entry["caption"] = state_node.is_valid() ? state_node->get_caption() : String();
				states.push_back(entry);
			}
			for (int i = 0; i < state_machine->get_transition_count(); i++) {
				Ref<AnimationNodeStateMachineTransition> transition = state_machine->get_transition(i);
				Dictionary entry;
				entry["from"] = String(state_machine->get_transition_from(i));
				entry["to"] = String(state_machine->get_transition_to(i));
				entry["switch_mode"] = 0;
				entry["advance_mode"] = 0;
				entry["advance_condition"] = String();
				entry["advance_expression"] = String();
				entry["xfade"] = 0.0;
				entry["priority"] = 1;
				if (transition.is_valid()) {
					entry["switch_mode"] = int(transition->get_switch_mode());
					entry["advance_mode"] = int(transition->get_advance_mode());
					entry["advance_condition"] = String(transition->get_advance_condition_name());
					entry["advance_expression"] = transition->get_advance_expression();
					entry["xfade"] = transition->get_xfade_time();
					entry["priority"] = transition->get_priority();
				}
				transitions.push_back(entry);
			}
			Ref<AnimationNodeStateMachinePlayback> playback = p_tree->get(SNAME("parameters/playback"));
			if (playback.is_valid()) {
				r_item["current_state"] = String(playback->get_current_node());
				r_item["fading_from"] = String(playback->get_fading_from_node());
				Array travel_path;
				for (const StringName &path_state : playback->get_travel_path()) {
					travel_path.push_back(String(path_state));
				}
				r_item["travel_path"] = travel_path;
				r_item["state_playing"] = playback->is_playing();
				r_item["state_end"] = playback->is_end();
				r_item["state_position"] = playback->get_current_play_pos();
				r_item["state_length"] = playback->get_current_length();
			}
		}

		AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(root_node.ptr());
		if (blend_tree) {
			r_item["is_blend_tree"] = true;
			for (const StringName &node_name : blend_tree->get_node_list()) {
				Ref<AnimationNode> child = blend_tree->get_node(node_name);
				const Vector2 position = blend_tree->get_node_position(node_name);
				Dictionary entry;
				entry["name"] = String(node_name);
				entry["type"] = child.is_valid() ? child->get_class() : String();
				entry["caption"] = child.is_valid() ? child->get_caption() : String();
				entry["x"] = position.x;
				entry["y"] = position.y;
				tree_nodes.push_back(entry);
			}
		}
	}

	r_item["states"] = states;
	r_item["transitions"] = transitions;
	r_item["tree_nodes"] = tree_nodes;

	Array parameters;
	List<PropertyInfo> property_list;
	p_tree->get_property_list(&property_list);
	for (const PropertyInfo &property : property_list) {
		const String name = property.name;
		if (!name.begins_with("parameters/")) {
			continue;
		}
		bool valid = false;
		const Variant value = p_tree->get(name, &valid);
		if (!valid) {
			continue;
		}
		Dictionary entry;
		entry["name"] = name;
		entry["type"] = Variant::get_type_name(property.type);
		entry["hint"] = property.hint_string;
		entry["value"] = value.get_type() == Variant::STRING ? String(value) : VariantUtilityFunctions::var_to_str(value);
		entry["read_only"] = bool(property.usage & PROPERTY_USAGE_READ_ONLY) || value.get_type() == Variant::OBJECT;
		parameters.push_back(entry);
	}
	r_item["parameters"] = parameters;
}

void EditorMobileBridge::_send_animation() {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Array items;
	Vector<Node *> nodes;
	if (root) {
		_collect_class_nodes(root, "AnimationPlayer", nodes);
		_collect_class_nodes(root, "AnimationTree", nodes);
	}
	for (Node *node : nodes) {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(node);
		if (!mixer) {
			continue;
		}
		AnimationPlayer *player = Object::cast_to<AnimationPlayer>(node);
		Dictionary item;
		item["id"] = _id_of(node);
		item["name"] = String(node->get_name());
		item["path"] = root ? String(root->get_path_to(node)) : String(node->get_path());
		item["kind"] = player ? "player" : "tree";
		item["active"] = mixer->is_active();
		item["current"] = player ? String(player->get_current_animation()) : String();
		Array animations;
		LocalVector<StringName> names;
		mixer->get_animation_list(&names);
		for (const StringName &name : names) {
			const Ref<Animation> &anim = mixer->get_animation(name);
			Dictionary entry;
			entry["name"] = String(name);
			entry["length"] = anim.is_valid() ? anim->get_length() : 0.0;
			entry["loop"] = anim.is_valid() ? int(anim->get_loop_mode()) : 0;
			entry["tracks"] = anim.is_valid() ? anim->get_track_count() : 0;
			animations.push_back(entry);
		}
		item["animations"] = animations;
		if (!player) {
			AnimationTree *tree = Object::cast_to<AnimationTree>(node);
			if (tree) {
				_fill_animation_tree_info(tree, item);
			}
		}
		items.push_back(item);
	}
	Dictionary event;
	event["type"] = "animation";
	event["items"] = items;
	_emit_event(event);
}

static Dictionary _animation_blend_point_entry(const Ref<AnimationRootNode> &p_node, int p_index, const Vector2 &p_position, const StringName &p_name) {
	Dictionary entry;
	entry["index"] = p_index;
	entry["x"] = p_position.x;
	entry["y"] = p_position.y;
	entry["name"] = String(p_name);
	entry["type"] = p_node.is_valid() ? p_node->get_class() : String();
	String animation_name;
	if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(p_node.ptr())) {
		animation_name = String(animation_node->get_animation());
	}
	entry["animation"] = animation_name;
	return entry;
}

void EditorMobileBridge::_send_animation_graph(const String &p_id, const Array &p_path) {
	AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(p_id));
	if (!tree) {
		return;
	}
	Ref<AnimationNode> graph = _resolve_animation_graph(tree, p_path);
	AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr());
	AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr());
	AnimationNodeBlendSpace2D *blend_space_2d = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr());
	AnimationNodeBlendSpace1D *blend_space_1d = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr());
	const bool is_state_machine = state_machine != nullptr;
	const bool is_blend_tree = blend_tree != nullptr;

	Dictionary event;
	event["type"] = "animation_graph";
	event["id"] = p_id;
	event["path"] = p_path;
	event["root_type"] = graph.is_valid() ? graph->get_class() : String();
	event["is_state_machine"] = is_state_machine;
	event["is_blend_tree"] = is_blend_tree;
	event["is_blend_space_2d"] = blend_space_2d != nullptr;
	event["is_blend_space_1d"] = blend_space_1d != nullptr;
	event["can_edit"] = is_state_machine || is_blend_tree || blend_space_2d != nullptr || blend_space_1d != nullptr;
	event["has_parent"] = p_path.size() > 0;
	event["allowed_types"] = _animation_graph_allowed_types(is_state_machine);


	LocalVector<StringName> animation_names;
	tree->get_animation_list(&animation_names);
	Array animations;
	for (const StringName &animation_name : animation_names) {
		animations.push_back(String(animation_name));
	}
	event["animations"] = animations;

	Array nodes;
	Array links;

	if (is_state_machine) {
		for (const StringName &state_name : state_machine->get_node_list()) {
			Ref<AnimationNode> state_node = state_machine->get_node(state_name);
			const Vector2 position = state_machine->get_node_position(state_name);
			Dictionary entry;
			entry["name"] = String(state_name);
			entry["type"] = state_node.is_valid() ? state_node->get_class() : String();
			entry["caption"] = state_node.is_valid() ? state_node->get_caption() : String();
			entry["x"] = position.x;
			entry["y"] = position.y;
			entry["is_start"] = state_name == SNAME("Start");
			entry["is_end"] = state_name == SNAME("End");
			entry["is_output"] = false;
			entry["can_enter"] = state_node.is_valid() && (Object::cast_to<AnimationNodeStateMachine>(state_node.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendTree>(state_node.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendSpace2D>(state_node.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendSpace1D>(state_node.ptr()) != nullptr);
			String animation_name;
			if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(state_node.ptr())) {
				animation_name = String(animation_node->get_animation());
			}
			entry["animation"] = animation_name;
			entry["inputs"] = Array();
			nodes.push_back(entry);
		}
		for (int i = 0; i < state_machine->get_transition_count(); i++) {
			Ref<AnimationNodeStateMachineTransition> transition = state_machine->get_transition(i);
			Dictionary entry;
			entry["from"] = String(state_machine->get_transition_from(i));
			entry["to"] = String(state_machine->get_transition_to(i));
			entry["port"] = -1;
			entry["switch_mode"] = transition.is_valid() ? int(transition->get_switch_mode()) : 0;
			entry["advance_mode"] = transition.is_valid() ? int(transition->get_advance_mode()) : 0;
			entry["advance_condition"] = transition.is_valid() ? String(transition->get_advance_condition_name()) : String();
			entry["advance_expression"] = transition.is_valid() ? transition->get_advance_expression() : String();
			entry["xfade"] = transition.is_valid() ? transition->get_xfade_time() : 0.0;
			entry["priority"] = transition.is_valid() ? transition->get_priority() : 1;
			links.push_back(entry);
		}
	} else if (is_blend_tree) {
		for (const StringName &node_name : blend_tree->get_node_list()) {
			Ref<AnimationNode> child = blend_tree->get_node(node_name);
			const Vector2 position = blend_tree->get_node_position(node_name);
			Dictionary entry;
			entry["name"] = String(node_name);
			entry["type"] = child.is_valid() ? child->get_class() : String();
			entry["caption"] = child.is_valid() ? child->get_caption() : String();
			entry["x"] = position.x;
			entry["y"] = position.y;
			entry["is_start"] = false;
			entry["is_end"] = false;
			entry["is_output"] = node_name == SNAME("output");
			entry["can_enter"] = child.is_valid() && (Object::cast_to<AnimationNodeStateMachine>(child.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendTree>(child.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendSpace2D>(child.ptr()) != nullptr || Object::cast_to<AnimationNodeBlendSpace1D>(child.ptr()) != nullptr);
			String animation_name;
			if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(child.ptr())) {
				animation_name = String(animation_node->get_animation());
			}
			entry["animation"] = animation_name;
			Array inputs;
			if (child.is_valid()) {
				for (int i = 0; i < child->get_input_count(); i++) {
					Dictionary port_entry;
					port_entry["name"] = child->get_input_name(i);
					port_entry["index"] = i;
					port_entry["connected_from"] = String();
					inputs.push_back(port_entry);
				}
			}
			entry["inputs"] = inputs;
			nodes.push_back(entry);
		}
		LocalVector<AnimationNodeBlendTree::NodeConnection> connections;
		blend_tree->get_node_connections(&connections);
		for (const AnimationNodeBlendTree::NodeConnection &connection : connections) {
			Dictionary entry;
			entry["from"] = String(connection.output_node);
			entry["to"] = String(connection.input_node);
			entry["port"] = connection.input_index;
			entry["switch_mode"] = 0;
			entry["advance_mode"] = 0;
			entry["advance_condition"] = String();
			entry["advance_expression"] = String();
			entry["xfade"] = 0.0;
			entry["priority"] = 1;
			links.push_back(entry);
		}
		for (int i = 0; i < links.size(); i++) {
			const Dictionary link = links[i];
			const String to_name = link["to"];
			const int port_index = int(link["port"]);
			for (int j = 0; j < nodes.size(); j++) {
				Dictionary node_entry = nodes[j];
				if (String(node_entry["name"]) != to_name) {
					continue;
				}
				Array inputs = node_entry["inputs"];
				if (port_index >= 0 && port_index < inputs.size()) {
					Dictionary port_entry = inputs[port_index];
					port_entry["connected_from"] = link["from"];
					inputs[port_index] = port_entry;
					node_entry["inputs"] = inputs;
					nodes[j] = node_entry;
				}
			}
		}
	}

	event["nodes"] = nodes;
	event["links"] = links;
	if (blend_space_2d) {
		Dictionary space;
		space["is_2d"] = true;
		const Vector2 min_space = blend_space_2d->get_min_space();
		const Vector2 max_space = blend_space_2d->get_max_space();
		const Vector2 snap = blend_space_2d->get_snap();
		space["min_x"] = min_space.x;
		space["min_y"] = min_space.y;
		space["max_x"] = max_space.x;
		space["max_y"] = max_space.y;
		space["snap_x"] = snap.x;
		space["snap_y"] = snap.y;
		space["blend_mode"] = int(blend_space_2d->get_blend_mode());
		space["sync_mode"] = int(blend_space_2d->get_sync_mode());
		space["cyclic_length"] = blend_space_2d->get_cyclic_length();
		space["x_label"] = blend_space_2d->get_x_label();
		space["y_label"] = blend_space_2d->get_y_label();
		space["auto_triangles"] = blend_space_2d->get_auto_triangles();
		Array points;
		for (int i = 0; i < blend_space_2d->get_blend_point_count(); i++) {
			points.push_back(_animation_blend_point_entry(
					blend_space_2d->get_blend_point_node(i),
					i,
					blend_space_2d->get_blend_point_position(i),
					blend_space_2d->get_blend_point_name(i)));
		}
		space["points"] = points;
		Array triangles;
		for (int i = 0; i < blend_space_2d->get_triangle_count(); i++) {
			Dictionary entry;
			entry["a"] = blend_space_2d->get_triangle_point(i, 0);
			entry["b"] = blend_space_2d->get_triangle_point(i, 1);
			entry["c"] = blend_space_2d->get_triangle_point(i, 2);
			triangles.push_back(entry);
		}
		space["triangles"] = triangles;
		event["blend_space"] = space;
	} else if (blend_space_1d) {
		Dictionary space;
		space["is_2d"] = false;
		space["min_x"] = blend_space_1d->get_min_space();
		space["min_y"] = 0.0;
		space["max_x"] = blend_space_1d->get_max_space();
		space["max_y"] = 0.0;
		space["snap_x"] = blend_space_1d->get_snap();
		space["snap_y"] = 0.0;
		space["blend_mode"] = int(blend_space_1d->get_blend_mode());
		space["sync_mode"] = int(blend_space_1d->get_sync_mode());
		space["cyclic_length"] = blend_space_1d->get_cyclic_length();
		space["x_label"] = blend_space_1d->get_value_label();
		space["y_label"] = String();
		space["auto_triangles"] = false;
		Array points;
		for (int i = 0; i < blend_space_1d->get_blend_point_count(); i++) {
			points.push_back(_animation_blend_point_entry(
					blend_space_1d->get_blend_point_node(i),
					i,
					Vector2(blend_space_1d->get_blend_point_position(i), 0.0f),
					blend_space_1d->get_blend_point_name(i)));
		}
		space["points"] = points;
		space["triangles"] = Array();
		event["blend_space"] = space;
	}
	_emit_event(event);
}

void EditorMobileBridge::_send_animation_detail(const String &p_id, const String &p_animation) {
	Node *node = _find_node(p_id);
	AnimationMixer *mixer = Object::cast_to<AnimationMixer>(node);
	if (!mixer) {
		return;
	}
	Ref<Animation> anim = mixer->get_animation(p_animation);
	if (anim.is_null()) {
		return;
	}

	AnimationPlayer *player = Object::cast_to<AnimationPlayer>(node);
	static const char *track_type_names[] = {
		"value", "position_3d", "rotation_3d", "scale_3d", "blend_shape",
		"method", "bezier", "audio", "animation"
	};

	Array tracks;
	for (int i = 0; i < anim->get_track_count(); i++) {
		Dictionary track;
		track["index"] = i;
		track["path"] = String(anim->track_get_path(i));
		const int type = int(anim->track_get_type(i));
		track["type"] = type;
		track["type_name"] = (type >= 0 && type < 9) ? String(track_type_names[type]) : String("track");
		track["enabled"] = anim->track_is_enabled(i);
		Array keys;
		const int key_count = anim->track_get_key_count(i);
		for (int k = 0; k < key_count; k++) {
			Dictionary key;
			key["time"] = anim->track_get_key_time(i, k);
			key["transition"] = anim->track_get_key_transition(i, k);
			String text = VariantUtilityFunctions::var_to_str(anim->track_get_key_value(i, k));
			if (text.length() > 120) {
				text = text.substr(0, 120) + "...";
			}
			key["value"] = text;
			keys.push_back(key);
		}
		track["keys"] = keys;
		tracks.push_back(track);
	}

	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Dictionary event;
	event["type"] = "animation_detail";
	event["id"] = p_id;
	event["name"] = String(node->get_name());
	event["path"] = root ? String(root->get_path_to(node)) : String(node->get_path());
	event["animation"] = p_animation;
	event["length"] = anim->get_length();
	event["step"] = anim->get_step();
	event["loop"] = int(anim->get_loop_mode());
	const bool current_matches = player && player->is_valid() && String(player->get_current_animation()) == p_animation;
	event["position"] = current_matches ? player->get_current_animation_position() : 0.0;
	event["playing"] = current_matches ? player->is_playing() : false;
	event["speed"] = current_matches ? player->get_playing_speed() : 1.0;
	event["tracks"] = tracks;
	_emit_event(event);
}

void EditorMobileBridge::_send_animation_position(const String &p_id) {
	Node *node = _find_node(p_id);
	AnimationPlayer *player = Object::cast_to<AnimationPlayer>(node);
	if (player) {
		Dictionary event;
		event["type"] = "animation_position";
		event["id"] = p_id;
		event["position"] = player->is_valid() ? player->get_current_animation_position() : 0.0;
		event["playing"] = player->is_playing();
		event["current"] = String(player->get_current_animation());
		event["speed"] = player->get_playing_speed();
		_emit_event(event);
		return;
	}

	AnimationTree *tree = Object::cast_to<AnimationTree>(node);
	if (!tree) {
		return;
	}
	Dictionary event;
	event["type"] = "animation_position";
	event["id"] = p_id;
	event["position"] = 0.0;
	event["playing"] = false;
	event["current"] = String();
	event["speed"] = 1.0;
	event["state_length"] = 0.0;
	event["fading_from"] = String();
	event["travel_path"] = Array();
	event["state_end"] = false;
	Ref<AnimationNodeStateMachinePlayback> playback = tree->get(SNAME("parameters/playback"));
	if (playback.is_valid()) {
		event["position"] = playback->get_current_play_pos();
		event["playing"] = playback->is_playing();
		event["current"] = String(playback->get_current_node());
		event["state_length"] = playback->get_current_length();
		event["fading_from"] = String(playback->get_fading_from_node());
		Array travel_path;
		for (const StringName &path_state : playback->get_travel_path()) {
			travel_path.push_back(String(path_state));
		}
		event["travel_path"] = travel_path;
		event["state_end"] = playback->is_end();
	}
	_emit_event(event);
}

void EditorMobileBridge::_send_node_preview(const String &p_id) {
	Node *node = _find_node(p_id);
	if (!node) {
		node = _selected_node();
	}
	if (!node) {
		return;
	}

	Ref<Texture2D> texture;
	String kind = "none";
	bool region_enabled = false;
	bool flip_h = false;
	bool flip_v = false;
	bool centered = true;
	Rect2 region;
	int hframes = 1;
	int vframes = 1;
	int frame = 0;
	Vector2 offset;
	Vector2 scale = Vector2(1, 1);
	double rotation = 0.0;
	Color modulate = Color(1, 1, 1, 1);

	if (Sprite2D *sprite = Object::cast_to<Sprite2D>(node)) {
		kind = "sprite2d";
		texture = sprite->get_texture();
		region_enabled = sprite->is_region_enabled();
		region = sprite->get_region_rect();
		flip_h = sprite->is_flipped_h();
		flip_v = sprite->is_flipped_v();
		centered = sprite->is_centered();
		offset = sprite->get_offset();
		hframes = sprite->get_hframes();
		vframes = sprite->get_vframes();
		frame = sprite->get_frame();
		scale = sprite->get_scale();
		rotation = sprite->get_rotation();
		modulate = sprite->get_modulate();
	} else if (AnimatedSprite2D *sprite = Object::cast_to<AnimatedSprite2D>(node)) {
		kind = "animated_sprite2d";
		Ref<SpriteFrames> frames = sprite->get_sprite_frames();
		if (frames.is_valid()) {
			const StringName animation = sprite->get_animation();
			const int count = frames->get_frame_count(animation);
			if (count > 0) {
				const int current = CLAMP(sprite->get_frame(), 0, count - 1);
				texture = frames->get_frame_texture(animation, current);
			}
		}
		flip_h = sprite->is_flipped_h();
		flip_v = sprite->is_flipped_v();
		centered = sprite->is_centered();
		offset = sprite->get_offset();
		scale = sprite->get_scale();
		rotation = sprite->get_rotation();
		modulate = sprite->get_modulate();
	} else if (TextureRect *rect = Object::cast_to<TextureRect>(node)) {
		kind = "texture_rect";
		texture = rect->get_texture();
		flip_h = rect->is_flipped_h();
		flip_v = rect->is_flipped_v();
		scale = rect->get_scale();
		rotation = rect->get_rotation();
		modulate = rect->get_modulate();
	} else if (Sprite3D *sprite = Object::cast_to<Sprite3D>(node)) {
		kind = "sprite3d";
		texture = sprite->get_texture();
		flip_h = sprite->is_flipped_h();
		flip_v = sprite->is_flipped_v();
		modulate = sprite->get_modulate();
		bool valid = false;
		const Variant scale_value = node->get("scale", &valid);
		if (valid && scale_value.get_type() == Variant::VECTOR3) {
			const Vector3 vector = scale_value;
			scale = Vector2(vector.x, vector.y);
		}
		const Variant rotation_value = node->get("rotation", &valid);
		if (valid && rotation_value.get_type() == Variant::VECTOR3) {
			const Vector3 vector = rotation_value;
			rotation = vector.y;
		}
	}

	Dictionary event;
	event["type"] = "node_preview";
	event["id"] = _id_of(node);
	event["node_class"] = node->get_class();
	event["kind"] = kind;
	event["has_texture"] = false;

	if (texture.is_valid()) {
		Ref<Image> image = texture->get_image();
		if (AtlasTexture *atlas = Object::cast_to<AtlasTexture>(texture.ptr())) {
			if (atlas->get_atlas().is_valid()) {
				image = atlas->get_atlas()->get_image();
				region = atlas->get_region();
				region_enabled = true;
			}
		}
		if (image.is_valid() && !image->is_empty()) {
			image = image->duplicate();
			if (image->is_compressed() && image->decompress() != OK) {
				image = Ref<Image>();
			}
		}
		if (image.is_valid() && !image->is_empty()) {
			const int original_width = image->get_width();
			const int original_height = image->get_height();
			// Mantém a textura em resolução nativa para a prévia ficar idêntica
			// ao recurso real. Só reduz texturas gigantes, com filtro de alta
			// qualidade para não perder nitidez.
			if (original_width > 4096 || original_height > 4096) {
				const float factor = 4096.0f / float(MAX(original_width, original_height));
				image->resize(MAX(1, int(original_width * factor)), MAX(1, int(original_height * factor)), Image::INTERPOLATE_LANCZOS);
			}
			const int width = image->get_width();
			const int height = image->get_height();
			const Vector<uint8_t> png = image->save_png_to_buffer();
			if (!png.is_empty()) {
				const String key = "preview_" + _id_of(node) + "_" + itos(width) + "x" + itos(height);
				event["has_texture"] = true;
				event["key"] = key;
				event["png"] = CryptoCore::b64_encode_str(png.ptr(), png.size());
				event["width"] = width;
				event["height"] = height;
				if (region_enabled && original_width > 0 && original_height > 0) {
					const float sx = float(width) / float(original_width);
					const float sy = float(height) / float(original_height);
					event["region_x"] = region.position.x * sx;
					event["region_y"] = region.position.y * sy;
					event["region_w"] = region.size.x * sx;
					event["region_h"] = region.size.y * sy;
				}
			}
		}
	}

	event["region_enabled"] = region_enabled;
	event["hframes"] = hframes;
	event["vframes"] = vframes;
	event["frame"] = frame;
	event["flip_h"] = flip_h;
	event["flip_v"] = flip_v;
	event["centered"] = centered;
	event["offset_x"] = offset.x;
	event["offset_y"] = offset.y;
	event["scale_x"] = scale.x;
	event["scale_y"] = scale.y;
	event["rotation"] = rotation;
	event["modulate"] = "#" + modulate.to_html();
	_emit_event(event);
}

void EditorMobileBridge::_send_frame_info(const String &p_id) {
	Node *node = _find_node(p_id);
	if (!node) {
		node = _selected_node();
	}
	if (!node) {
		return;
	}

	Dictionary event;
	event["type"] = "sprite_frames_info";
	event["id"] = _id_of(node);
	event["kind"] = "none";
	event["hframes"] = 1;
	event["vframes"] = 1;
	event["total_frames"] = 0;
	event["frame"] = 0;
	event["animation"] = "";
	Array animations;

	if (Sprite2D *sprite = Object::cast_to<Sprite2D>(node)) {
		event["kind"] = "sprite2d";
		const int hframes = MAX(sprite->get_hframes(), 1);
		const int vframes = MAX(sprite->get_vframes(), 1);
		event["hframes"] = hframes;
		event["vframes"] = vframes;
		event["total_frames"] = hframes * vframes;
		event["frame"] = sprite->get_frame();
	} else if (Sprite3D *sprite = Object::cast_to<Sprite3D>(node)) {
		event["kind"] = "sprite3d";
		const int hframes = MAX(sprite->get_hframes(), 1);
		const int vframes = MAX(sprite->get_vframes(), 1);
		event["hframes"] = hframes;
		event["vframes"] = vframes;
		event["total_frames"] = hframes * vframes;
		event["frame"] = sprite->get_frame();
	} else if (AnimatedSprite2D *sprite = Object::cast_to<AnimatedSprite2D>(node)) {
		event["kind"] = "animated_sprite2d";
		Ref<SpriteFrames> frames = sprite->get_sprite_frames();
		const StringName current = sprite->get_animation();
		event["animation"] = String(current);
		event["frame"] = sprite->get_frame();
		if (frames.is_valid()) {
			int total = frames->get_frame_count(current);
			for (const String &name : frames->get_animation_names()) {
				Dictionary entry;
				const int count = frames->get_frame_count(name);
				entry["name"] = name;
				entry["frames"] = count;
				entry["speed"] = frames->get_animation_speed(name);
				animations.push_back(entry);
				if (name == String(current)) {
					total = count;
				}
			}
			event["total_frames"] = total;
		}
	} else if (AnimatedSprite3D *sprite = Object::cast_to<AnimatedSprite3D>(node)) {
		event["kind"] = "animated_sprite3d";
		Ref<SpriteFrames> frames = sprite->get_sprite_frames();
		const StringName current = sprite->get_animation();
		event["animation"] = String(current);
		event["frame"] = sprite->get_frame();
		if (frames.is_valid()) {
			int total = frames->get_frame_count(current);
			for (const String &name : frames->get_animation_names()) {
				Dictionary entry;
				const int count = frames->get_frame_count(name);
				entry["name"] = name;
				entry["frames"] = count;
				entry["speed"] = frames->get_animation_speed(name);
				animations.push_back(entry);
				if (name == String(current)) {
					total = count;
				}
			}
			event["total_frames"] = total;
		}
	}
	event["animations"] = animations;
	_emit_event(event);
}

void EditorMobileBridge::_send_tilemap() {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Array items;
	Vector<Node *> nodes;
	if (root) {
		_collect_class_nodes(root, "TileMapLayer", nodes);
	}
	for (Node *node : nodes) {
		TileMapLayer *layer = Object::cast_to<TileMapLayer>(node);
		if (!layer) {
			continue;
		}
		Ref<TileSet> tile_set = layer->get_tile_set();
		Dictionary item;
		item["id"] = _id_of(node);
		item["name"] = String(node->get_name());
		item["path"] = root ? String(root->get_path_to(node)) : String(node->get_path());
		item["tile_set"] = tile_set.is_valid() ? tile_set->get_path() : String();
		item["used_cells"] = layer->get_used_cells().size();
		Array sources;
		if (tile_set.is_valid()) {
			for (int i = 0; i < tile_set->get_source_count(); i++) {
				const int source_id = tile_set->get_source_id(i);
				Ref<TileSetSource> source = tile_set->get_source(source_id);
				TileSetAtlasSource *atlas = Object::cast_to<TileSetAtlasSource>(source.ptr());
				Dictionary entry;
				entry["id"] = source_id;
				entry["texture"] = atlas && atlas->get_texture().is_valid() ? atlas->get_texture()->get_path() : String();
				entry["tiles"] = atlas ? atlas->get_tiles_count() : 0;
				entry["name"] = atlas && atlas->get_texture().is_valid() && !atlas->get_texture()->get_path().is_empty() ? String(atlas->get_texture()->get_path().get_file()) : vformat("Fonte %d", source_id);
				sources.push_back(entry);
			}
		}
		item["sources"] = sources;
		items.push_back(item);
	}
	Dictionary event;
	event["type"] = "tilemap";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_theme() {
	Ref<Theme> theme;
	String source = "editor";
	Node *selected = _selected_node();
	Control *control = Object::cast_to<Control>(selected);
	if (control && control->get_theme().is_valid()) {
		theme = control->get_theme();
		source = "node";
	}
	if (theme.is_null()) {
		theme = EditorNode::get_singleton()->get_editor_theme();
	}
	Array types;
	if (theme.is_valid()) {
		List<StringName> type_list;
		theme->get_type_list(&type_list);
		for (const StringName &type : type_list) {
			if (types.size() >= 80) {
				break;
			}
			Dictionary entry;
			entry["name"] = String(type);
			Array colors;
			List<StringName> names;
			theme->get_color_list(type, &names);
			for (const StringName &name : names) {
				Dictionary color;
				color["name"] = String(name);
				color["value"] = "#" + theme->get_color(name, type).to_html();
				colors.push_back(color);
			}
			entry["colors"] = colors;
			Array constants;
			names.clear();
			theme->get_constant_list(type, &names);
			for (const StringName &name : names) {
				Dictionary constant;
				constant["name"] = String(name);
				constant["value"] = itos(theme->get_constant(name, type));
				constants.push_back(constant);
			}
			entry["constants"] = constants;
			Array font_sizes;
			names.clear();
			theme->get_font_size_list(type, &names);
			for (const StringName &name : names) {
				Dictionary font_size;
				font_size["name"] = String(name);
				font_size["value"] = itos(theme->get_font_size(name, type));
				font_sizes.push_back(font_size);
			}
			entry["font_sizes"] = font_sizes;
			Array fonts;
			names.clear();
			theme->get_font_list(type, &names);
			for (const StringName &name : names) {
				fonts.push_back(String(name));
			}
			entry["fonts"] = fonts;
			Array styles;
			names.clear();
			theme->get_stylebox_list(type, &names);
			for (const StringName &name : names) {
				styles.push_back(String(name));
			}
			entry["styles"] = styles;
			Array icons;
			names.clear();
			theme->get_icon_list(type, &names);
			for (const StringName &name : names) {
				icons.push_back(String(name));
			}
			entry["icons"] = icons;
			types.push_back(entry);
		}
	}
	Dictionary event;
	event["type"] = "theme";
	event["source"] = source;
	event["items"] = types;
	_emit_event(event);
}

void EditorMobileBridge::_send_spriteframes() {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Array items;
	Vector<Node *> nodes;
	if (root) {
		_collect_class_nodes(root, "AnimatedSprite2D", nodes);
		_collect_class_nodes(root, "AnimatedSprite3D", nodes);
	}
	for (Node *node : nodes) {
		Ref<SpriteFrames> frames;
		String animation;
		bool playing = false;
		AnimatedSprite2D *sprite2d = Object::cast_to<AnimatedSprite2D>(node);
		AnimatedSprite3D *sprite3d = Object::cast_to<AnimatedSprite3D>(node);
		if (sprite2d) {
			frames = sprite2d->get_sprite_frames();
			animation = String(sprite2d->get_animation());
			playing = sprite2d->is_playing();
		} else if (sprite3d) {
			frames = sprite3d->get_sprite_frames();
			animation = String(sprite3d->get_animation());
			playing = sprite3d->is_playing();
		} else {
			continue;
		}
		Dictionary item;
		item["id"] = _id_of(node);
		item["name"] = String(node->get_name());
		item["path"] = root ? String(root->get_path_to(node)) : String(node->get_path());
		item["animation"] = animation;
		item["playing"] = playing;
		Array animations;
		if (frames.is_valid()) {
			for (const String &name : frames->get_animation_names()) {
				Dictionary entry;
				entry["name"] = name;
				entry["speed"] = frames->get_animation_speed(name);
				entry["loop"] = frames->get_animation_loop(name);
				Array frame_items;
				const int count = frames->get_frame_count(name);
				for (int i = 0; i < count && i < 200; i++) {
					Ref<Texture2D> texture = frames->get_frame_texture(name, i);
					Dictionary frame;
					frame["texture"] = texture.is_valid() ? texture->get_path() : String();
					frame["duration"] = frames->get_frame_duration(name, i);
					frame_items.push_back(frame);
				}
				entry["frames"] = frame_items;
				entry["frame_count"] = count;
				animations.push_back(entry);
			}
		}
		item["animations"] = animations;
		items.push_back(item);
	}
	Dictionary event;
	event["type"] = "spriteframes";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_shader() {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Array items;
	Vector<Node *> nodes;
	if (root) {
		_collect_all_nodes(root, nodes);
	}
	for (Node *node : nodes) {
		Ref<Material> material;
		CanvasItem *canvas = Object::cast_to<CanvasItem>(node);
		GeometryInstance3D *geometry = Object::cast_to<GeometryInstance3D>(node);
		if (canvas) {
			material = canvas->get_material();
		}
		if (material.is_null() && geometry) {
			material = geometry->get_material_override();
		}
		ShaderMaterial *shader_material = Object::cast_to<ShaderMaterial>(material.ptr());
		if (!shader_material) {
			continue;
		}
		Ref<Shader> shader = shader_material->get_shader();
		Dictionary item;
		item["id"] = _id_of(node);
		item["name"] = String(node->get_name());
		item["path"] = root ? String(root->get_path_to(node)) : String(node->get_path());
		item["shader"] = shader.is_valid() ? shader->get_path() : String();
		Array params;
		if (shader.is_valid()) {
			List<PropertyInfo> uniforms;
			shader->get_shader_uniform_list(&uniforms);
			for (const PropertyInfo &uniform : uniforms) {
				Dictionary param;
				param["name"] = String(uniform.name);
				param["type"] = Variant::get_type_name(uniform.type);
				param["value"] = _variant_text(shader_material->get_shader_parameter(uniform.name));
				params.push_back(param);
			}
		}
		item["params"] = params;
		items.push_back(item);
		if (items.size() >= 100) {
			break;
		}
	}
	Dictionary event;
	event["type"] = "shader";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_search(const String &p_query) {
	Array items;
	const String query = p_query.strip_edges();
	if (!query.is_empty()) {
		Vector<String> pending;
		pending.push_back("res://");
		int found = 0;
		while (!pending.is_empty() && found < 200) {
			const String dir = pending[pending.size() - 1];
			pending.remove_at(pending.size() - 1);
			Ref<DirAccess> access = DirAccess::open(dir);
			if (access.is_null()) {
				continue;
			}
			access->list_dir_begin();
			String entry = access->get_next();
			while (!entry.is_empty() && found < 200) {
				if (entry.begins_with(".")) {
					entry = access->get_next();
					continue;
				}
				const String full = dir.path_join(entry);
				if (access->current_is_dir()) {
					if (entry != ".godot" && entry != "node_modules" && entry != "android") {
						pending.push_back(full);
					}
				} else if (_is_text_path(full)) {
					const String text = FileAccess::get_file_as_string(full);
					int line = 1;
					int start = 0;
					while (start <= text.length() && found < 200) {
						const int newline = text.find("\n", start);
						const String line_text = newline < 0 ? text.substr(start) : text.substr(start, newline - start);
						const int column = line_text.findn(query);
						if (column >= 0) {
							Dictionary item;
							item["path"] = full;
							item["line"] = line;
							item["column"] = column + 1;
							item["text"] = line_text.strip_edges().left(220);
							items.push_back(item);
							found++;
						}
						if (newline < 0) {
							break;
						}
						start = newline + 1;
						line++;
					}
				}
				entry = access->get_next();
			}
			access->list_dir_end();
		}
	}
	Dictionary event;
	event["type"] = "search";
	event["query"] = query;
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_project_settings() {
	Array items;
	List<PropertyInfo> properties;
	ProjectSettings::get_singleton()->get_property_list(&properties);
	for (const PropertyInfo &info : properties) {
		if (!(info.usage & PROPERTY_USAGE_EDITOR) || (info.usage & PROPERTY_USAGE_INTERNAL)) {
			continue;
		}
		const String name = String(info.name);
		if (name.is_empty()) {
			continue;
		}
		const Variant value = ProjectSettings::get_singleton()->get_setting(name);
		String text = _variant_text(value);
		if (text.length() > 600) {
			text = text.substr(0, 600);
		}
		Dictionary item;
		item["name"] = name;
		item["value"] = text;
		item["type"] = Variant::get_type_name(info.type);
		item["hint"] = info.hint_string;
		item["restart"] = bool(info.usage & PROPERTY_USAGE_RESTART_IF_CHANGED);
		String kind = "text";
		switch (info.type) {
			case Variant::BOOL:
				kind = "bool";
				break;
			case Variant::INT:
			case Variant::FLOAT:
				kind = "number";
				break;
			case Variant::COLOR:
				kind = "color";
				break;
			default:
				break;
		}
		item["kind"] = kind;
		items.push_back(item);
		if (items.size() >= 2000) {
			break;
		}
	}
	Dictionary event;
	event["type"] = "project_settings";
	event["items"] = items;
	_emit_event(event);
}

void EditorMobileBridge::_send_project_setting(const String &p_name) {
	if (p_name.is_empty()) {
		return;
	}
	const Variant value = ProjectSettings::get_singleton()->get_setting(p_name);
	Dictionary event;
	event["type"] = "project_setting_value";
	event["name"] = p_name;
	event["value"] = _variant_text(value);
	event["type_name"] = Variant::get_type_name(value.get_type());
	_emit_event(event);
}

void EditorMobileBridge::_hook_runtime_errors() {
	if (runtime_error_hooked) {
		return;
	}
	EditorDebuggerNode *debugger = EditorDebuggerNode::get_singleton();
	if (!debugger) {
		return;
	}
	ScriptEditorDebugger *session = debugger->get_default_debugger();
	if (!session) {
		return;
	}
	if (!session->is_connected("runtime_error", callable_mp(this, &EditorMobileBridge::_on_runtime_error))) {
		session->connect("runtime_error", callable_mp(this, &EditorMobileBridge::_on_runtime_error));
	}
	runtime_error_hooked = true;
}

void EditorMobileBridge::_on_runtime_error(const String &p_message) {
	if (runtime_error_handling || p_message.strip_edges().is_empty()) {
		return;
	}
	EditorInterface *editor_interface = EditorInterface::get_singleton();
	const bool playing = editor_interface && editor_interface->is_playing_scene();

	Dictionary event;
	event["type"] = "runtime_error";
	event["message"] = p_message;
	event["playing"] = playing;
	_emit_event(event);

	if (playing) {
		// GodotMagic: um erro durante o teste encerra o jogo e devolve o usuário
		// ao editor, onde o popup com o erro é exibido. O stop é adiado para não
		// destruir a sessão do depurador no meio do processamento da mensagem.
		runtime_error_handling = true;
		editor_interface->call_deferred("stop_playing_scene");
	}
}

String EditorMobileBridge::_state_signature() {
	EditorNode *editor = EditorNode::get_singleton();
	EditorData &data = EditorNode::get_editor_data();
	EditorPlugin *plugin = EditorNode::get_editor_main_screen()->get_selected_plugin();
	Node *root = editor->get_edited_scene();
	const List<Node *> selection = editor->get_editor_selection()->get_full_selected_node_list();
	Window *dialog = _top_dialog();
	String signature;
	signature += plugin ? plugin->get_plugin_name() : String();
	signature += "|";
	signature += itos(data.get_edited_scene_count());
	signature += "|";
	signature += root ? root->get_scene_file_path() : String();
	signature += "|";
	signature += root ? itos(root->get_child_count(true)) : "0";
	signature += "|";
	signature += itos(selection.size());
	if (!selection.is_empty()) {
		signature += "|";
		signature += _id_of(selection.front()->get());
	}
	signature += "|";
	signature += panel_title;
	signature += "|";
	signature += itos(inspect_path.size());
	signature += "|";
	signature += itos(EditorInterface::get_singleton()->is_playing_scene());
	signature += "|";
	signature += dialog ? dialog->get_title() : String();
	return signature;
}

void EditorMobileBridge::_hide_desktop_ui() {
	EditorNode *editor = EditorNode::get_singleton();
	if (!editor->is_distraction_free_mode_enabled()) {
		editor->set_distraction_free_mode(true);
	}
	_hide(Object::cast_to<Control>(EditorNode::get_title_bar()));
	_hide(Object::cast_to<Control>(EditorNode::get_bottom_panel()));
	_hide(Object::cast_to<Control>(EditorSceneTabs::get_singleton()));
	if (CanvasItemEditor::get_singleton()) {
		_hide(Object::cast_to<Control>(CanvasItemEditor::get_singleton()->get_child(0)));
	}
	if (Node3DEditor::get_singleton()) {
		_hide(Object::cast_to<Control>(Node3DEditor::get_singleton()->get_child(0)));
	}
}

void EditorMobileBridge::_run_command(const Dictionary &p_command) {
	EditorNode *editor = EditorNode::get_singleton();
	EditorInterface *editor_interface = EditorInterface::get_singleton();
	EditorUndoRedoManager *undo_redo = EditorUndoRedoManager::get_singleton();
	const String cmd = p_command.get("cmd", "");
	const String value = p_command.get("value", "");
	const String path = p_command.get("path", "");
	Node *root = editor->get_edited_scene();

	if (cmd == "screen") {
		editor_interface->set_main_screen_editor(value);
	} else if (cmd == "button") {
		Button *button = Object::cast_to<Button>(_object_from(value));
		if (button && !button->is_disabled()) {
			if (button->is_toggle_mode()) {
				button->set_pressed(button->get_button_group().is_valid() ? true : !button->is_pressed());
			}
			button->emit_signal(SNAME("pressed"));
		}
	} else if (cmd == "menu") {
		_send_menu(value);
	} else if (cmd == "menu_activate") {
		PopupMenu *menu = _resolve_menu(value, nullptr);
		const int index = String(p_command.get("index", "-1")).to_int();
		if (menu && index >= 0 && index < menu->get_item_count() && !menu->is_item_disabled(index)) {
			menu->activate_item(index);
			menu->emit_signal(SNAME("popup_hide"));
		}
	} else if (cmd == "docks") {
		Array docks;
		_collect_docks(editor, docks);
		// Painéis que não são EditorDock (saída, depurador, áudio...) ganham
		// uma entrada virtual para ficarem acessíveis na aba Compose.
		const struct {
			const char *kind;
			const char *title;
			const char *icon;
		} virtual_docks[] = {
			{ "history", "Histórico", "History" },
			{ "groups", "Grupos", "Groups" },
			{ "signals", "Sinais", "Signals" },
			{ "import", "Importação", "Import" },
			{ "output", "Saída", "Script" },
			{ "debugger", "Depurador", "Error" },
			{ "audio", "Áudio", "AudioStreamPlayer" },
		};
		for (const auto &entry : virtual_docks) {
			const String kind = entry.kind;
			bool present = false;
			for (int i = 0; i < docks.size(); i++) {
				const Dictionary existing = docks[i];
				if (String(existing.get("kind", "")) == kind) {
					present = true;
					break;
				}
			}
			if (!present) {
				Dictionary item;
				item["id"] = "virtual:" + kind;
				item["title"] = String(entry.title);
				item["icon"] = String(entry.icon);
				item["kind"] = kind;
				docks.push_back(item);
			}
		}
		Dictionary event;
		event["type"] = "docks";
		event["items"] = docks;
		_emit_event(event);
	} else if (cmd == "history") {
		_send_history();
	} else if (cmd == "groups") {
		_send_groups();
	} else if (cmd == "signals") {
		_send_signals();
	} else if (cmd == "output") {
		_send_output();
	} else if (cmd == "output_clear") {
		if (EditorNode::get_log()) {
			EditorNode::get_log()->clear();
		}
		_send_output();
	} else if (cmd == "audio") {
		_send_audio();
	} else if (cmd == "imports") {
		_send_imports();
	} else if (cmd == "import_info") {
		_send_import_info(value);
	} else if (cmd == "import_reimport") {
		Vector<String> files;
		files.push_back(value);
		EditorFileSystem::get_singleton()->reimport_files(files);
		_send_import_info(value);
	} else if (cmd == "group_add" || cmd == "group_remove") {
		Node *node = _selected_node();
		const String group_name = value.strip_edges();
		if (node && !group_name.is_empty()) {
			undo_redo->create_action(cmd == "group_add" ? "Adicionar grupo" : "Remover grupo");
			if (cmd == "group_add") {
				undo_redo->add_do_method(node, "add_to_group", StringName(group_name), true);
				undo_redo->add_undo_method(node, "remove_from_group", StringName(group_name));
			} else {
				undo_redo->add_do_method(node, "remove_from_group", StringName(group_name));
				undo_redo->add_undo_method(node, "add_to_group", StringName(group_name), true);
			}
			undo_redo->commit_action();
			_send_groups();
		}
	} else if (cmd == "audio_volume") {
		AudioServer::get_singleton()->set_bus_volume_db(path.to_int(), value.to_float());
		_send_audio();
	} else if (cmd == "audio_mute") {
		AudioServer::get_singleton()->set_bus_mute(path.to_int(), value == "true");
		_send_audio();
	} else if (cmd == "audio_solo") {
		AudioServer::get_singleton()->set_bus_solo(path.to_int(), value == "true");
		_send_audio();
	} else if (cmd == "animation") {
		_send_animation();
	} else if (cmd == "animation_play") {
		AnimationPlayer *player = Object::cast_to<AnimationPlayer>(_find_node(path));
		if (player) {
			player->play(value);
		}
		_send_animation();
		_send_animation_detail(path, value);
		_send_animation_position(path);
	} else if (cmd == "animation_stop") {
		AnimationPlayer *player = Object::cast_to<AnimationPlayer>(_find_node(path));
		if (player) {
			player->stop();
		}
		_send_animation();
		_send_animation_position(path);
	} else if (cmd == "animation_active") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		if (mixer) {
			mixer->set_active(value == "true");
		}
		_send_animation();
	} else if (cmd == "animation_detail") {
		_send_animation_detail(path, value);
	} else if (cmd == "animation_position") {
		_send_animation_position(path);
	} else if (cmd == "animation_tree_parameter") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (!tree || value.is_empty()) {
			return;
		}
		bool valid = false;
		const Variant current = tree->get(value, &valid);
		if (!valid) {
			return;
		}
		const String text = p_command.get("text", "");
		Variant parsed;
		bool ok = true;
		switch (current.get_type()) {
			case Variant::BOOL:
				parsed = text.strip_edges() == "true";
				break;
			case Variant::INT:
				parsed = text.strip_edges().to_int();
				break;
			case Variant::FLOAT:
				parsed = text.strip_edges().replace(",", ".").to_float();
				break;
			case Variant::STRING:
				parsed = text;
				break;
			case Variant::STRING_NAME:
				parsed = StringName(text);
				break;
			case Variant::NODE_PATH:
				parsed = NodePath(text);
				break;
			default:
				ok = _parse_variant(text, parsed);
				break;
		}
		if (!ok) {
			return;
		}
		tree->set(value, parsed);
		editor_interface->mark_scene_as_unsaved();
		_send_animation();
		_send_animation_position(path);
	} else if (cmd == "animation_tree_expression_base") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			String base = String(p_command.get("text", "")).strip_edges();
			if (base.is_empty()) {
				base = ".";
			}
			tree->set_advance_expression_base_node(NodePath(base));
			editor_interface->mark_scene_as_unsaved();
			_send_animation();
		}
	} else if (cmd == "animation_tree_travel" || cmd == "animation_tree_start") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (!tree) {
			return;
		}
		Ref<AnimationNodeStateMachinePlayback> playback = tree->get(SNAME("parameters/playback"));
		if (playback.is_valid()) {
			if (cmd == "animation_tree_start") {
				playback->start(value);
			} else {
				playback->travel(value);
			}
			if (!tree->is_active()) {
				tree->set_active(true);
			}
		}
		_send_animation();
		_send_animation_position(path);
	} else if (cmd == "animation_tree_next") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			Ref<AnimationNodeStateMachinePlayback> playback = tree->get(SNAME("parameters/playback"));
			if (playback.is_valid()) {
				playback->next();
			}
			_send_animation();
			_send_animation_position(path);
		}
	} else if (cmd == "animation_tree_stop") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			Ref<AnimationNodeStateMachinePlayback> playback = tree->get(SNAME("parameters/playback"));
			if (playback.is_valid()) {
				playback->stop();
			}
			_send_animation();
			_send_animation_position(path);
		}
	} else if (cmd == "animation_graph") {
		_send_animation_graph(path, _animation_graph_path_from_command(p_command));
	} else if (cmd == "animation_tree_add_node") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String type = p_command.get("type", "");
			String node_name = String(p_command.get("name", "")).strip_edges();
			const float pos_x = String(p_command.get("x", "0")).to_float();
			const float pos_y = String(p_command.get("y", "0")).to_float();
			if (graph.is_valid() && !type.is_empty()) {
				Object *object = ClassDB::instantiate(type);
				AnimationNode *animation_node = Object::cast_to<AnimationNode>(object);
				if (animation_node) {
					Ref<AnimationNode> new_node = Ref<AnimationNode>(animation_node);
					if (AnimationNodeAnimation *anim_node = Object::cast_to<AnimationNodeAnimation>(animation_node)) {
						anim_node->set_animation(StringName(p_command.get("animation", "")));
					}
					if (node_name.is_empty()) {
						node_name = type.replace_first("AnimationNode", "");
					}
					if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
						int base = 1;
						String final_name = node_name;
						while (state_machine->has_node(final_name)) {
							base++;
							final_name = node_name + " " + itos(base);
						}
						state_machine->add_node(StringName(final_name), new_node, Vector2(pos_x, pos_y));
						String from_name = p_command.get("from", "");
						if (from_name.is_empty()) {
							from_name = "Start";
						}
						if (from_name != final_name && from_name != "End" && final_name != "Start" && !state_machine->has_transition(StringName(from_name), StringName(final_name))) {
							Ref<AnimationNodeStateMachineTransition> transition;
							transition.instantiate();
							state_machine->add_transition(StringName(from_name), StringName(final_name), transition);
						}
					} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
						if (!Object::cast_to<AnimationNodeOutput>(animation_node)) {
							int base = 1;
							String final_name = node_name;
							while (blend_tree->has_node(final_name)) {
								base++;
								final_name = node_name + " " + itos(base);
							}
							blend_tree->add_node(StringName(final_name), new_node, Vector2(pos_x, pos_y));
						}
					}
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			}
		}
	} else if (cmd == "animation_tree_remove_node") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String node_name = String(p_command.get("name", ""));
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				if (node_name != "Start" && node_name != "End" && state_machine->has_node(node_name)) {
					state_machine->remove_node(StringName(node_name));
				}
			} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
				if (node_name != "output" && blend_tree->has_node(node_name)) {
					blend_tree->remove_node(StringName(node_name));
				}
			}
			editor_interface->mark_scene_as_unsaved();
			_send_animation_graph(path, graph_path);
			_send_animation();
		}
	} else if (cmd == "animation_tree_connect") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String from_name = p_command.get("from", "");
			const String to_name = p_command.get("to", "");
			const int port_index = String(p_command.get("port", "-1")).to_int();
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				if (!from_name.is_empty() && !to_name.is_empty() && from_name != "End" && to_name != "Start" && from_name != to_name && state_machine->has_node(from_name) && state_machine->has_node(to_name) && !state_machine->has_transition(StringName(from_name), StringName(to_name))) {
					Ref<AnimationNodeStateMachineTransition> transition;
					transition.instantiate();
					state_machine->add_transition(StringName(from_name), StringName(to_name), transition);
				}
			} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
				if (port_index >= 0 && blend_tree->has_node(from_name) && blend_tree->has_node(to_name)) {
					blend_tree->connect_node(StringName(to_name), port_index, StringName(from_name));
				}
			}
			editor_interface->mark_scene_as_unsaved();
			_send_animation_graph(path, graph_path);
			_send_animation();
		}
	} else if (cmd == "animation_tree_disconnect") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String from_name = p_command.get("from", "");
			const String to_name = p_command.get("to", "");
			const int port_index = String(p_command.get("port", "-1")).to_int();
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				state_machine->remove_transition(StringName(from_name), StringName(to_name));
			} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
				if (port_index >= 0) {
					blend_tree->disconnect_node(StringName(to_name), port_index);
				}
			}
			editor_interface->mark_scene_as_unsaved();
			_send_animation_graph(path, graph_path);
			_send_animation();
		}
	} else if (cmd == "animation_tree_move_node") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String node_name = p_command.get("name", "");
			const float pos_x = String(p_command.get("x", "0")).to_float();
			const float pos_y = String(p_command.get("y", "0")).to_float();
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				if (state_machine->has_node(node_name)) {
					state_machine->set_node_position(StringName(node_name), Vector2(pos_x, pos_y));
				}
			} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
				if (blend_tree->has_node(node_name)) {
					blend_tree->set_node_position(StringName(node_name), Vector2(pos_x, pos_y));
				}
			}
			editor_interface->mark_scene_as_unsaved();
		}
	} else if (cmd == "animation_tree_rename_node") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String old_name = p_command.get("old", "");
			const String new_name = String(p_command.get("new", "")).strip_edges();
			if (!old_name.is_empty() && !new_name.is_empty() && old_name != new_name) {
				if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
					if (old_name != "Start" && old_name != "End" && !state_machine->has_node(new_name)) {
						state_machine->rename_node(StringName(old_name), StringName(new_name));
					}
				} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
					if (old_name != "output" && !blend_tree->has_node(new_name)) {
						blend_tree->rename_node(StringName(old_name), StringName(new_name));
					}
				}
				editor_interface->mark_scene_as_unsaved();
				_send_animation_graph(path, graph_path);
				_send_animation();
			}
		}
	} else if (cmd == "animation_tree_set_transition") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				const String from_name = p_command.get("from", "");
				const String to_name = p_command.get("to", "");
				for (int i = 0; i < state_machine->get_transition_count(); i++) {
					if (String(state_machine->get_transition_from(i)) != from_name || String(state_machine->get_transition_to(i)) != to_name) {
						continue;
					}
					Ref<AnimationNodeStateMachineTransition> transition = state_machine->get_transition(i);
					if (transition.is_valid()) {
						transition->set_switch_mode(AnimationNodeStateMachineTransition::SwitchMode(String(p_command.get("switch_mode", "0")).to_int()));
						transition->set_advance_mode(AnimationNodeStateMachineTransition::AdvanceMode(String(p_command.get("advance_mode", "1")).to_int()));
						transition->set_advance_condition(StringName(p_command.get("advance_condition", "")));
						transition->set_advance_expression(String(p_command.get("advance_expression", "")));
						transition->set_xfade_time(String(p_command.get("xfade", "0")).to_float());
						transition->set_priority(String(p_command.get("priority", "1")).to_int());
					}
					break;
				}
				editor_interface->mark_scene_as_unsaved();
				_send_animation_graph(path, graph_path);
				_send_animation();
			}
		}
	} else if (cmd == "animation_tree_set_animation") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String node_name = p_command.get("name", "");
			Ref<AnimationNode> target_node;
			if (AnimationNodeStateMachine *state_machine = Object::cast_to<AnimationNodeStateMachine>(graph.ptr())) {
				target_node = state_machine->get_node(StringName(node_name));
			} else if (AnimationNodeBlendTree *blend_tree = Object::cast_to<AnimationNodeBlendTree>(graph.ptr())) {
				target_node = blend_tree->get_node(StringName(node_name));
			}
			if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(target_node.ptr())) {
				animation_node->set_animation(StringName(p_command.get("animation", "")));
				editor_interface->mark_scene_as_unsaved();
				_send_animation_graph(path, graph_path);
				_send_animation();
			}
		}
	} else if (cmd == "animation_tree_add_point") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const String animation_name = String(p_command.get("animation", "")).strip_edges();
			const String base_name = String(p_command.get("name", "")).strip_edges();
			const float pos_x = String(p_command.get("x", "0")).to_float();
			const float pos_y = String(p_command.get("y", "0")).to_float();
			Ref<AnimationNodeAnimation> point_node;
			point_node.instantiate();
			point_node->set_animation(StringName(animation_name));
			if (AnimationNodeBlendSpace2D *blend_space = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr())) {
				if (blend_space->get_blend_point_count() < 64) {
					String point_name = base_name;
					if (point_name.is_empty()) {
						point_name = animation_name.is_empty() ? "Point" : animation_name;
					}
					const String stem = point_name;
					int suffix = 1;
					while (blend_space->find_blend_point_by_name(StringName(point_name)) >= 0) {
						suffix++;
						point_name = stem + " " + itos(suffix);
					}
					blend_space->add_blend_point(point_node, Vector2(pos_x, pos_y), -1, StringName(point_name));
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			} else if (AnimationNodeBlendSpace1D *blend_space = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr())) {
				if (blend_space->get_blend_point_count() < 64) {
					String point_name = base_name;
					if (point_name.is_empty()) {
						point_name = animation_name.is_empty() ? "Point" : animation_name;
					}
					const String stem = point_name;
					int suffix = 1;
					while (blend_space->find_blend_point_by_name(StringName(point_name)) >= 0) {
						suffix++;
						point_name = stem + " " + itos(suffix);
					}
					blend_space->add_blend_point(point_node, pos_x, -1, StringName(point_name));
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			}
		}
	} else if (cmd == "animation_tree_remove_point") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const int index = String(p_command.get("index", "-1")).to_int();
			if (AnimationNodeBlendSpace2D *blend_space = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr())) {
				if (index >= 0 && index < blend_space->get_blend_point_count()) {
					blend_space->remove_blend_point(index);
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			} else if (AnimationNodeBlendSpace1D *blend_space = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr())) {
				if (index >= 0 && index < blend_space->get_blend_point_count()) {
					blend_space->remove_blend_point(index);
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			}
		}
	} else if (cmd == "animation_tree_move_point") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const int index = String(p_command.get("index", "-1")).to_int();
			const float pos_x = String(p_command.get("x", "0")).to_float();
			const float pos_y = String(p_command.get("y", "0")).to_float();
			if (AnimationNodeBlendSpace2D *blend_space = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr())) {
				if (index >= 0 && index < blend_space->get_blend_point_count()) {
					blend_space->set_blend_point_position(index, Vector2(pos_x, pos_y));
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
				}
			} else if (AnimationNodeBlendSpace1D *blend_space = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr())) {
				if (index >= 0 && index < blend_space->get_blend_point_count()) {
					blend_space->set_blend_point_position(index, pos_x);
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
				}
			}
		}
	} else if (cmd == "animation_tree_set_point_animation") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const int index = String(p_command.get("index", "-1")).to_int();
			const String animation_name = String(p_command.get("animation", "")).strip_edges();
			Ref<AnimationRootNode> point_node;
			if (AnimationNodeBlendSpace2D *space = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr())) {
				if (index >= 0 && index < space->get_blend_point_count()) {
					point_node = space->get_blend_point_node(index);
					if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(point_node.ptr())) {
						animation_node->set_animation(StringName(animation_name));
					} else {
						Ref<AnimationNodeAnimation> replacement;
						replacement.instantiate();
						replacement->set_animation(StringName(animation_name));
						space->set_blend_point_node(index, replacement);
					}
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			} else if (AnimationNodeBlendSpace1D *space = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr())) {
				if (index >= 0 && index < space->get_blend_point_count()) {
					point_node = space->get_blend_point_node(index);
					if (AnimationNodeAnimation *animation_node = Object::cast_to<AnimationNodeAnimation>(point_node.ptr())) {
						animation_node->set_animation(StringName(animation_name));
					} else {
						Ref<AnimationNodeAnimation> replacement;
						replacement.instantiate();
						replacement->set_animation(StringName(animation_name));
						space->set_blend_point_node(index, replacement);
					}
					editor_interface->mark_scene_as_unsaved();
					_send_animation_graph(path, graph_path);
					_send_animation();
				}
			}
		}
	} else if (cmd == "animation_tree_blend_space") {
		AnimationTree *tree = Object::cast_to<AnimationTree>(_find_node(path));
		if (tree) {
			const Array graph_path = _animation_graph_path_from_command(p_command);
			Ref<AnimationNode> graph = _resolve_animation_graph(tree, graph_path);
			const int blend_mode = String(p_command.get("blend_mode", "0")).to_int();
			const int sync_mode = String(p_command.get("sync_mode", "0")).to_int();
			const double cyclic_length = String(p_command.get("cyclic_length", "0")).to_float();
			const String x_label = p_command.get("x_label", "");
			const String y_label = p_command.get("y_label", "");
			const bool auto_triangles = String(p_command.get("auto_triangles", "true")).to_lower() == "true";
			if (AnimationNodeBlendSpace2D *blend_space = Object::cast_to<AnimationNodeBlendSpace2D>(graph.ptr())) {
				blend_space->set_min_space(Vector2(String(p_command.get("min_x", "-1")).to_float(), String(p_command.get("min_y", "-1")).to_float()));
				blend_space->set_max_space(Vector2(String(p_command.get("max_x", "1")).to_float(), String(p_command.get("max_y", "1")).to_float()));
				blend_space->set_snap(Vector2(String(p_command.get("snap_x", "0.1")).to_float(), String(p_command.get("snap_y", "0.1")).to_float()));
				blend_space->set_blend_mode(AnimationNodeBlendSpace2D::BlendMode(CLAMP(blend_mode, 0, 2)));
				blend_space->set_sync_mode(AnimationNodeBlendSpace2D::SyncMode(CLAMP(sync_mode, 0, 3)));
				blend_space->set_cyclic_length(cyclic_length);
				blend_space->set_x_label(x_label);
				blend_space->set_y_label(y_label);
				blend_space->set_auto_triangles(auto_triangles);
				editor_interface->mark_scene_as_unsaved();
				_send_animation_graph(path, graph_path);
				_send_animation();
			} else if (AnimationNodeBlendSpace1D *blend_space = Object::cast_to<AnimationNodeBlendSpace1D>(graph.ptr())) {
				blend_space->set_min_space(String(p_command.get("min_x", "-1")).to_float());
				blend_space->set_max_space(String(p_command.get("max_x", "1")).to_float());
				blend_space->set_snap(String(p_command.get("snap_x", "0.1")).to_float());
				blend_space->set_blend_mode(AnimationNodeBlendSpace1D::BlendMode(CLAMP(blend_mode, 0, 2)));
				blend_space->set_sync_mode(AnimationNodeBlendSpace1D::SyncMode(CLAMP(sync_mode, 0, 3)));
				blend_space->set_cyclic_length(cyclic_length);
				blend_space->set_value_label(x_label);
				editor_interface->mark_scene_as_unsaved();
				_send_animation_graph(path, graph_path);
				_send_animation();
			}
		}
	} else if (cmd == "node_preview") {
		_send_node_preview(value);
	} else if (cmd == "animation_frames_info") {
		_send_frame_info(value);
	} else if (cmd == "animation_seek") {
		const String anim_name = p_command.get("animation", "");
		AnimationPlayer *player = Object::cast_to<AnimationPlayer>(_find_node(path));
		if (player) {
			if (!anim_name.is_empty() && String(player->get_current_animation()) != anim_name) {
				player->play(anim_name);
				player->pause();
			}
			player->seek(value.to_float(), true);
		}
		_send_animation_detail(path, anim_name);
		_send_animation_position(path);
	} else if (cmd == "animation_key_move") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const int key = String(p_command.get("key", "-1")).to_int();
		const double time = String(p_command.get("time", "0")).to_float();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count() && key >= 0 && key < anim->track_get_key_count(track)) {
			const double old_time = anim->track_get_key_time(track, key);
			const int key_count = anim->track_get_key_count(track);
			bool blocked = false;
			int new_index = 0;
			for (int i = 0; i < key_count; i++) {
				if (i == key) {
					continue;
				}
				const double other_time = anim->track_get_key_time(track, i);
				if (Math::is_equal_approx(other_time, time)) {
					blocked = true;
					break;
				}
				if (other_time < time) {
					new_index++;
				}
			}
			if (!blocked) {
				undo_redo->create_action("Mover chave de animação");
				undo_redo->add_do_method(anim.ptr(), "track_set_key_time", track, key, time);
				undo_redo->add_undo_method(anim.ptr(), "track_set_key_time", track, new_index, old_time);
				undo_redo->commit_action();
				editor_interface->mark_scene_as_unsaved();
				_send_animation_detail(path, anim_name);
			}
		}
	} else if (cmd == "animation_key_insert") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const double time = String(p_command.get("time", "0")).to_float();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count()) {
			Variant key_value;
			bool can_insert = true;
			switch (anim->track_get_type(track)) {
				case Animation::TYPE_VALUE:
					key_value = anim->value_track_interpolate(track, time);
					break;
				case Animation::TYPE_POSITION_3D:
					key_value = anim->position_track_interpolate(track, time);
					break;
				case Animation::TYPE_ROTATION_3D:
					key_value = anim->rotation_track_interpolate(track, time);
					break;
				case Animation::TYPE_SCALE_3D:
					key_value = anim->scale_track_interpolate(track, time);
					break;
				case Animation::TYPE_BLEND_SHAPE:
					key_value = anim->blend_shape_track_interpolate(track, time);
					break;
				default:
					can_insert = false;
					break;
			}
			if (can_insert) {
				int existing = -1;
				const int key_count = anim->track_get_key_count(track);
				for (int i = 0; i < key_count; i++) {
					if (Math::is_equal_approx(anim->track_get_key_time(track, i), time)) {
						existing = i;
						break;
					}
				}
				Variant old_value;
				real_t old_transition = 1.0f;
				if (existing >= 0) {
					old_value = anim->track_get_key_value(track, existing);
					old_transition = anim->track_get_key_transition(track, existing);
				}
				const int index = anim->track_insert_key(track, time, key_value);
				if (index >= 0) {
					undo_redo->create_action("Inserir chave de animação");
					undo_redo->add_do_method(anim.ptr(), "track_insert_key", track, time, key_value);
					if (existing >= 0) {
						undo_redo->add_undo_method(anim.ptr(), "track_insert_key", track, time, old_value, old_transition);
					} else {
						undo_redo->add_undo_method(anim.ptr(), "track_remove_key", track, index);
					}
					undo_redo->commit_action(false);
					if (time > anim->get_length()) {
						anim->set_length(time);
					}
					editor_interface->mark_scene_as_unsaved();
					_send_animation_detail(path, anim_name);
				}
			}
		}
	} else if (cmd == "animation_key_insert_value") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const double time = String(p_command.get("time", "0")).to_float();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count()) {
			const String text = String(p_command.get("value", ""));
			Variant key_value = VariantUtilityFunctions::str_to_var(text);
			if (key_value.get_type() == Variant::NIL && !text.strip_edges().is_empty()) {
				key_value = text;
			}
			int existing = -1;
			const int key_count = anim->track_get_key_count(track);
			for (int i = 0; i < key_count; i++) {
				if (Math::is_equal_approx(anim->track_get_key_time(track, i), time)) {
					existing = i;
					break;
				}
			}
			Variant old_value;
			real_t old_transition = 1.0f;
			if (existing >= 0) {
				old_value = anim->track_get_key_value(track, existing);
				old_transition = anim->track_get_key_transition(track, existing);
			}
			const int index = anim->track_insert_key(track, MAX(time, 0.0), key_value);
			if (index >= 0) {
				undo_redo->create_action("Inserir frame manual");
				undo_redo->add_do_method(anim.ptr(), "track_insert_key", track, MAX(time, 0.0), key_value);
				if (existing >= 0) {
					undo_redo->add_undo_method(anim.ptr(), "track_insert_key", track, MAX(time, 0.0), old_value, old_transition);
				} else {
					undo_redo->add_undo_method(anim.ptr(), "track_remove_key", track, index);
				}
				undo_redo->commit_action(false);
				if (time > anim->get_length()) {
					anim->set_length(time);
				}
				editor_interface->mark_scene_as_unsaved();
				_send_animation_detail(path, anim_name);
			}
		}
	} else if (cmd == "animation_key_remove") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const int key = String(p_command.get("key", "-1")).to_int();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count() && key >= 0 && key < anim->track_get_key_count(track)) {
			const double time = anim->track_get_key_time(track, key);
			const Variant key_value = anim->track_get_key_value(track, key);
			const real_t transition = anim->track_get_key_transition(track, key);
			undo_redo->create_action("Remover chave de animação");
			undo_redo->add_do_method(anim.ptr(), "track_remove_key", track, key);
			undo_redo->add_undo_method(anim.ptr(), "track_insert_key", track, time, key_value, transition);
			undo_redo->commit_action();
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
		}
	} else if (cmd == "animation_key_value") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const int key = String(p_command.get("key", "-1")).to_int();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count() && key >= 0 && key < anim->track_get_key_count(track)) {
			const String text = String(p_command.get("value", ""));
			Variant new_value = VariantUtilityFunctions::str_to_var(text);
			if (new_value.get_type() == Variant::NIL && !text.strip_edges().is_empty()) {
				new_value = text;
			}
			const Variant old_value = anim->track_get_key_value(track, key);
			undo_redo->create_action("Editar valor da chave");
			undo_redo->add_do_method(anim.ptr(), "track_set_key_value", track, key, new_value);
			undo_redo->add_undo_method(anim.ptr(), "track_set_key_value", track, key, old_value);
			undo_redo->commit_action();
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
		}
	} else if (cmd == "animation_key_transition") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		const int key = String(p_command.get("key", "-1")).to_int();
		const double transition = String(p_command.get("transition", "1")).to_float();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count() && key >= 0 && key < anim->track_get_key_count(track)) {
			const real_t old_transition = anim->track_get_key_transition(track, key);
			undo_redo->create_action("Editar transição da chave");
			undo_redo->add_do_method(anim.ptr(), "track_set_key_transition", track, key, transition);
			undo_redo->add_undo_method(anim.ptr(), "track_set_key_transition", track, key, old_transition);
			undo_redo->commit_action();
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
		}
	} else if (cmd == "animation_track_remove") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count()) {
			anim->remove_track(track);
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
			_send_animation();
		}
	} else if (cmd == "animation_track_enabled") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		const int track = String(p_command.get("track", "-1")).to_int();
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid() && track >= 0 && track < anim->get_track_count()) {
			const bool enabled = value == "true";
			const bool old = anim->track_is_enabled(track);
			undo_redo->create_action("Alternar trilha de animação");
			undo_redo->add_do_method(anim.ptr(), "track_set_enabled", track, enabled);
			undo_redo->add_undo_method(anim.ptr(), "track_set_enabled", track, old);
			undo_redo->commit_action();
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
		}
	} else if (cmd == "animation_loop") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid()) {
			const int mode = value.to_int();
			const int old = int(anim->get_loop_mode());
			undo_redo->create_action("Alterar loop da animação");
			undo_redo->add_do_method(anim.ptr(), "set_loop_mode", mode);
			undo_redo->add_undo_method(anim.ptr(), "set_loop_mode", old);
			undo_redo->commit_action();
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
			_send_animation();
		}
	} else if (cmd == "animation_create") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		if (!mixer) {
			return;
		}
		String anim_name = value.strip_edges();
		if (anim_name.is_empty()) {
			anim_name = "NovaAnimacao";
		}
		Ref<AnimationLibrary> library;
		if (mixer->has_animation_library(StringName())) {
			library = mixer->get_animation_library(StringName());
		} else {
			library.instantiate();
			mixer->add_animation_library(StringName(), library);
		}
		if (library.is_null()) {
			return;
		}
		const String base = anim_name;
		int suffix = 2;
		while (library->has_animation(anim_name)) {
			anim_name = base + " " + itos(suffix++);
		}
		Ref<Animation> anim;
		anim.instantiate();
		anim->set_length(1.0);
		if (library->add_animation(anim_name, anim) != OK) {
			return;
		}
		if (AnimationPlayer *player = Object::cast_to<AnimationPlayer>(mixer)) {
			if (!player->is_playing()) {
				player->set_current_animation(anim_name);
			}
		}
		editor_interface->mark_scene_as_unsaved();
		_send_animation();
		_send_animation_detail(path, anim_name);
	} else if (cmd == "animation_remove") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		if (!mixer) {
			return;
		}
		Ref<Animation> anim = mixer->get_animation(value);
		if (anim.is_valid()) {
			Ref<AnimationLibrary> library = mixer->get_animation_library(mixer->find_animation_library(anim));
			if (library.is_valid()) {
				library->remove_animation(value);
				editor_interface->mark_scene_as_unsaved();
				_send_animation();
			}
		}
	} else if (cmd == "animation_length") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		if (anim.is_valid()) {
			const double length = MAX(value.to_float(), 0.01);
			anim->set_length(length);
			editor_interface->mark_scene_as_unsaved();
			_send_animation_detail(path, anim_name);
			_send_animation();
		}
	} else if (cmd == "animation_track_add") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		const String anim_name = p_command.get("animation", "");
		Ref<Animation> anim = mixer ? mixer->get_animation(anim_name) : Ref<Animation>();
		Node *target = _find_node(p_command.get("node", ""));
		const String property = String(p_command.get("property", "")).strip_edges();
		if (anim.is_null() || !target || property.is_empty()) {
			return;
		}
		bool value_valid = false;
		const Variant key_value = target->get(StringName(property), &value_valid);
		if (!value_valid) {
			return;
		}
		Node *anim_root = mixer->get_node_or_null(mixer->get_root_node());
		if (!anim_root) {
			anim_root = mixer;
		}
		String relative = ".";
		if (anim_root && anim_root != target) {
			relative = String(anim_root->get_path_to(target));
		}
		const double time = MAX(value.to_float(), 0.0);
		const NodePath track_path = NodePath(relative + ":" + property);
		int track = -1;
		for (int i = 0; i < anim->get_track_count(); i++) {
			if (anim->track_get_type(i) == Animation::TYPE_VALUE && String(anim->track_get_path(i)) == String(track_path)) {
				track = i;
				break;
			}
		}
		if (track < 0) {
			track = anim->add_track(Animation::TYPE_VALUE);
			if (track < 0) {
				return;
			}
			anim->track_set_path(track, track_path);
			if (property == "frame" || property == "visible" || property == "animation") {
				anim->track_set_interpolation_type(track, Animation::INTERPOLATION_NEAREST);
			}
		}
		anim->track_insert_key(track, time, key_value);
		if (time > anim->get_length()) {
			anim->set_length(time + 0.5);
		}
		editor_interface->mark_scene_as_unsaved();
		_send_animation_detail(path, anim_name);
		_send_animation();
	} else if (cmd == "animation_frames_build") {
		AnimationMixer *mixer = Object::cast_to<AnimationMixer>(_find_node(path));
		if (!mixer) {
			return;
		}
		String anim_name = String(p_command.get("animation", value)).strip_edges();
		if (anim_name.is_empty()) {
			anim_name = "frames";
		}
		Ref<Animation> anim = mixer->get_animation(anim_name);
		if (anim.is_null()) {
			Ref<AnimationLibrary> library;
			if (mixer->has_animation_library(StringName())) {
				library = mixer->get_animation_library(StringName());
			} else {
				library.instantiate();
				mixer->add_animation_library(StringName(), library);
			}
			if (library.is_null()) {
				return;
			}
			const String base = anim_name;
			int suffix = 2;
			while (library->has_animation(anim_name)) {
				anim_name = base + " " + itos(suffix++);
			}
			anim.instantiate();
			anim->set_length(1.0);
			if (library->add_animation(anim_name, anim) != OK) {
				return;
			}
		}
		Node *target = _find_node(p_command.get("node", ""));
		if (!target) {
			target = _selected_node();
		}
		if (!target) {
			return;
		}
		const String property = String(p_command.get("property", "frame")).strip_edges().is_empty() ? String("frame") : String(p_command.get("property", "frame"));
		int total_frames = 0;
		if (Sprite2D *sprite = Object::cast_to<Sprite2D>(target)) {
			total_frames = MAX(sprite->get_hframes(), 1) * MAX(sprite->get_vframes(), 1);
		} else if (Sprite3D *sprite = Object::cast_to<Sprite3D>(target)) {
			total_frames = MAX(sprite->get_hframes(), 1) * MAX(sprite->get_vframes(), 1);
		} else if (AnimatedSprite2D *sprite = Object::cast_to<AnimatedSprite2D>(target)) {
			Ref<SpriteFrames> frames = sprite->get_sprite_frames();
			if (frames.is_valid()) {
				total_frames = frames->get_frame_count(sprite->get_animation());
			}
		} else if (AnimatedSprite3D *sprite = Object::cast_to<AnimatedSprite3D>(target)) {
			Ref<SpriteFrames> frames = sprite->get_sprite_frames();
			if (frames.is_valid()) {
				total_frames = frames->get_frame_count(sprite->get_animation());
			}
		}
		int from = String(p_command.get("from", "0")).to_int();
		int to = String(p_command.get("to", "-1")).to_int();
		from = MAX(from, 0);
		if (to < 0) {
			to = total_frames > 0 ? total_frames - 1 : from;
		}
		if (total_frames > 0) {
			to = MIN(to, total_frames - 1);
			from = MIN(from, to);
		}
		if (to < from) {
			to = from;
		}
		const int fps = MAX(1, String(p_command.get("fps", "10")).to_int());
		const bool loop = String(p_command.get("loop", "true")) == "true";
		const bool manual = String(p_command.get("manual", "false")) == "true";
		if (manual) {
			to = from;
		}
		Node *anim_root = mixer->get_node_or_null(mixer->get_root_node());
		if (!anim_root) {
			anim_root = mixer;
		}
		String relative = ".";
		if (anim_root && anim_root != target) {
			relative = String(anim_root->get_path_to(target));
		}
		const NodePath track_path = NodePath(relative + ":" + property);
		int track = -1;
		for (int i = 0; i < anim->get_track_count(); i++) {
			if (anim->track_get_type(i) == Animation::TYPE_VALUE && String(anim->track_get_path(i)) == String(track_path)) {
				track = i;
				break;
			}
		}
		if (track >= 0) {
			while (anim->track_get_key_count(track) > 0) {
				anim->track_remove_key(track, 0);
			}
		} else {
			track = anim->add_track(Animation::TYPE_VALUE);
			if (track < 0) {
				return;
			}
			anim->track_set_path(track, track_path);
		}
		anim->track_set_interpolation_type(track, Animation::INTERPOLATION_NEAREST);
		const int count = to - from + 1;
		for (int i = 0; i < count; i++) {
			anim->track_insert_key(track, double(i) / double(fps), Variant(from + i));
		}
		anim->set_step(1.0 / double(fps));
		if (manual) {
			anim->set_length(MAX(1.0, anim->get_length()));
		} else {
			anim->set_length(MAX(double(count) / double(fps), 0.01));
		}
		anim->set_loop_mode(loop ? Animation::LOOP_LINEAR : Animation::LOOP_NONE);
		if (AnimationPlayer *player = Object::cast_to<AnimationPlayer>(mixer)) {
			if (!player->is_playing()) {
				player->set_current_animation(anim_name);
			}
		}
		editor_interface->mark_scene_as_unsaved();
		_send_animation_detail(path, anim_name);
		_send_animation();
	} else if (cmd == "tilemap") {
		_send_tilemap();
	} else if (cmd == "theme") {
		_send_theme();
	} else if (cmd == "spriteframes") {
		_send_spriteframes();
	} else if (cmd == "spriteframes_play") {
		Node *node = _find_node(path);
		AnimatedSprite2D *sprite2d = Object::cast_to<AnimatedSprite2D>(node);
		AnimatedSprite3D *sprite3d = Object::cast_to<AnimatedSprite3D>(node);
		if (sprite2d) {
			sprite2d->play(value);
		} else if (sprite3d) {
			sprite3d->play(value);
		}
		_send_spriteframes();
	} else if (cmd == "spriteframes_stop") {
		Node *node = _find_node(path);
		AnimatedSprite2D *sprite2d = Object::cast_to<AnimatedSprite2D>(node);
		AnimatedSprite3D *sprite3d = Object::cast_to<AnimatedSprite3D>(node);
		if (sprite2d) {
			sprite2d->stop();
		} else if (sprite3d) {
			sprite3d->stop();
		}
		_send_spriteframes();
	} else if (cmd == "shader") {
		_send_shader();
	} else if (cmd == "shader_param") {
		Node *node = _find_node(value);
		Ref<Material> material;
		CanvasItem *canvas = Object::cast_to<CanvasItem>(node);
		GeometryInstance3D *geometry = Object::cast_to<GeometryInstance3D>(node);
		if (canvas) {
			material = canvas->get_material();
		}
		if (material.is_null() && geometry) {
			material = geometry->get_material_override();
		}
		ShaderMaterial *shader_material = Object::cast_to<ShaderMaterial>(material.ptr());
		if (shader_material) {
			Variant parsed;
			const String text = String(p_command.get("text", ""));
			if (_parse_variant(text, parsed)) {
				shader_material->set_shader_parameter(StringName(path), parsed);
			}
		}
		_send_shader();
	} else if (cmd == "search") {
		_send_search(value);
	} else if (cmd == "dock_generic") {
		_send_dock_generic(value);
	} else if (cmd == "project_settings") {
		_send_project_settings();
	} else if (cmd == "project_setting_get") {
		_send_project_setting(value);
	} else if (cmd == "project_setting_set") {
		const String name = String(p_command.get("name", ""));
		const Variant current = ProjectSettings::get_singleton()->get_setting(name);
		Variant parsed;
		bool valid = true;
		switch (current.get_type()) {
			case Variant::BOOL:
				parsed = value == "true";
				break;
			case Variant::INT:
				parsed = value.to_int();
				break;
			case Variant::FLOAT:
				parsed = value.to_float();
				break;
			case Variant::STRING:
			case Variant::STRING_NAME:
				parsed = value;
				break;
			case Variant::NODE_PATH:
				parsed = NodePath(value);
				break;
			default:
				valid = _parse_variant(value, parsed);
				break;
		}
		if (valid && !name.is_empty()) {
			ProjectSettings::get_singleton()->set_setting(name, parsed);
			ProjectSettings::get_singleton()->save();
			_send_project_setting(name);
		}
		_send_project_settings();
	} else if (cmd == "panel") {
		_open_panel(value);
	} else if (cmd == "close_native") {
		Window *dialog = _top_dialog();
		if (dialog) {
			dialog->emit_signal(SNAME("close_requested"));
			if (dialog->is_visible()) {
				dialog->hide();
			}
		} else if (panel_dock.is_valid()) {
			_close_panel();
		} else {
			editor_interface->set_main_screen_editor(root && root->is_class("Node3D") ? "3D" : "2D");
		}
	} else if (cmd == "focus") {
		if (value == "3D") {
			Node3DEditor::get_singleton()->get_editor_viewport(0)->focus_selection();
		} else {
			CanvasItemEditor::get_singleton()->focus_selection();
		}
	} else if (cmd == "save") {
		// Salva cena por cena, sem gerar thumbnail/parar o jogo. Evita o crash
		// que acontecia ao salvar uma cena recém-criada no celular.
		EditorData &data = EditorNode::get_editor_data();
		for (int i = 0; i < data.get_edited_scene_count(); i++) {
			const String scene_path = data.get_scene_path(i);
			if (!scene_path.is_empty()) {
				editor->save_scene_if_open(scene_path);
			}
		}
	} else if (cmd == "undo") {
		editor->undo();
	} else if (cmd == "redo") {
		editor->redo();
	} else if (cmd == "play") {
		if (root) {
			editor->save_all_scenes();
			runtime_error_handling = false;
			editor_interface->play_current_scene();
		}
	} else if (cmd == "play_project") {
		editor->save_all_scenes();
		runtime_error_handling = false;
		if (String(GLOBAL_GET("application/run/main_scene")).is_empty() && root && !root->get_scene_file_path().is_empty()) {
			ProjectSettings::get_singleton()->set_setting("application/run/main_scene", root->get_scene_file_path());
			ProjectSettings::get_singleton()->save();
		}
		editor_interface->play_main_scene();
	} else if (cmd == "stop") {
		editor_interface->stop_playing_scene();
	} else if (cmd == "open") {
		editor->open_scene(value);
	} else if (cmd == "scene_tab" || cmd == "close_tab") {
		const int index = value.to_int();
		if (index >= 0 && index < EditorNode::get_editor_data().get_edited_scene_count()) {
			editor->_set_current_scene(index);
			if (cmd == "close_tab") {
				editor->trigger_menu_option(EditorNode::SCENE_CLOSE, false);
			}
		}
	} else if (cmd == "new_scene") {
		if (!path.begins_with("res://") || FileAccess::exists(path) || !ClassDB::is_parent_class(value, "Node") || !ClassDB::can_instantiate(value)) {
			return;
		}
		Node *node = Object::cast_to<Node>(ClassDB::instantiate(value));
		ERR_FAIL_NULL(node);
		String root_name = path.get_file().get_basename().to_pascal_case();
		if (root_name.is_empty()) {
			root_name = "NewScene";
		}
		node->set_name(root_name);
		Ref<PackedScene> scene;
		scene.instantiate();
		const Error packed = scene->pack(node);
		memdelete(node);
		if (packed == OK && ResourceSaver::save(scene, path) == OK) {
			EditorFileSystem::get_singleton()->update_file(path);
			EditorInterface::get_singleton()->open_scene_from_path(path);
		}
	} else if (cmd == "select") {
		_select_node(_find_node(value));
	} else if (cmd == "select_toggle") {
		Node *node = _find_node(value);
		if (node) {
			EditorSelection *selection = editor->get_editor_selection();
			if (selection->is_selected(node)) {
				selection->remove_node(node);
			} else {
				selection->add_node(node);
			}
			selection->update();
		}
	} else if (cmd == "toggle_visible") {
		Node *node = _find_node(value);
		if (node) {
			bool valid = false;
			const Variant visible = node->get(SNAME("visible"), &valid);
			if (valid) {
				undo_redo->create_action("Visibilidade");
				undo_redo->add_do_property(node, "visible", !bool(visible));
				undo_redo->add_undo_property(node, "visible", visible);
				undo_redo->commit_action();
			}
		}
	} else if (cmd == "rename_node") {
		Node *node = _selected_node();
		const String name = value.validate_node_name();
		if (node && !name.is_empty()) {
			undo_redo->create_action("Renomear nó");
			undo_redo->add_do_property(node, "name", name);
			undo_redo->add_undo_property(node, "name", node->get_name());
			undo_redo->commit_action();
		}
	} else if (cmd == "tree_tool") {
		static const struct {
			const char *name;
			int tool;
		} tools[] = {
			{ "new", SceneTreeDock::TOOL_NEW },
			{ "instantiate", SceneTreeDock::TOOL_INSTANTIATE },
			{ "cut", SceneTreeDock::TOOL_CUT },
			{ "copy", SceneTreeDock::TOOL_COPY },
			{ "paste", SceneTreeDock::TOOL_PASTE },
			{ "paste_sibling", SceneTreeDock::TOOL_PASTE_AS_SIBLING },
			{ "duplicate", SceneTreeDock::TOOL_DUPLICATE },
			{ "move_up", SceneTreeDock::TOOL_MOVE_UP },
			{ "move_down", SceneTreeDock::TOOL_MOVE_DOWN },
			{ "reparent", SceneTreeDock::TOOL_REPARENT },
			{ "reparent_new", SceneTreeDock::TOOL_REPARENT_TO_NEW_NODE },
			{ "change_type", SceneTreeDock::TOOL_CHANGE_TYPE },
			{ "attach_script", SceneTreeDock::TOOL_ATTACH_SCRIPT },
			{ "detach_script", SceneTreeDock::TOOL_DETACH_SCRIPT },
			{ "extend_script", SceneTreeDock::TOOL_EXTEND_SCRIPT },
			{ "make_root", SceneTreeDock::TOOL_MAKE_ROOT },
			{ "save_branch", SceneTreeDock::TOOL_NEW_SCENE_FROM },
			{ "unique_name", SceneTreeDock::TOOL_TOGGLE_SCENE_UNIQUE_NAME },
			{ "editable_children", SceneTreeDock::TOOL_SCENE_EDITABLE_CHILDREN },
			{ "make_local", SceneTreeDock::TOOL_SCENE_MAKE_LOCAL },
			{ "open_instance", SceneTreeDock::TOOL_SCENE_OPEN },
			{ "documentation", SceneTreeDock::TOOL_OPEN_DOCUMENTATION },
			{ "delete", SceneTreeDock::TOOL_ERASE },
		};
		for (const auto &entry : tools) {
			if (value == entry.name) {
				// A exclusão já foi confirmada na interface Compose.
				SceneTreeDock::get_singleton()->_tool_selected(entry.tool, value == "delete");
				break;
			}
		}
	} else if (cmd == "add_node") {
		if (!root || !ClassDB::is_parent_class(value, "Node") || !ClassDB::can_instantiate(value)) {
			return;
		}
		Node *parent = _selected_node() ? _selected_node() : root;
		Node *node = Object::cast_to<Node>(ClassDB::instantiate(value));
		ERR_FAIL_NULL(node);
		node->set_name(value);
		undo_redo->create_action("Adicionar nó");
		undo_redo->add_do_method(parent, "add_child", node, true);
		undo_redo->add_do_method(node, "set_owner", root);
		undo_redo->add_do_reference(node);
		undo_redo->add_undo_method(parent, "remove_child", node);
		undo_redo->commit_action();
		_select_node(node);
	} else if (cmd == "instantiate_scene") {
		if (!root || !value.begins_with("res://")) {
			return;
		}
		Ref<PackedScene> packed = ResourceLoader::load(value);
		if (packed.is_null()) {
			return;
		}
		Node *instance = packed->instantiate();
		if (!instance) {
			return;
		}
		Node *parent = _selected_node() ? _selected_node() : root;
		if (!parent) {
			parent = root;
		}
		undo_redo->create_action("Instanciar cena");
		undo_redo->add_do_method(parent, "add_child", instance, true);
		undo_redo->add_do_method(instance, "set_owner", root);
		undo_redo->add_do_reference(instance);
		undo_redo->add_undo_method(parent, "remove_child", instance);
		undo_redo->commit_action();
		editor_interface->mark_scene_as_unsaved();
		_select_node(instance);
	} else if (cmd == "node_types") {
		LocalVector<StringName> classes;
		ClassDB::get_inheriters_from_class("Node", classes);
		classes.push_back("Node");
		Vector<String> names;
		for (const StringName &name : classes) {
			if (ClassDB::can_instantiate(name) && ClassDB::get_api_type(name) != ClassDB::API_EDITOR) {
				names.push_back(String(name));
			}
		}
		names.sort();
		Array items;
		for (const String &name : names) {
			Dictionary item;
			item["name"] = name;
			item["parent"] = String(ClassDB::get_parent_class(StringName(name)));
			items.push_back(item);
		}
		Dictionary event;
		event["type"] = "node_types";
		event["items"] = items;
		_emit_event(event);
	} else if (cmd == "set_property") {
		_set_property(StringName(path), p_command.get("value", ""));
	} else if (cmd == "revert_property") {
		Object *object = _inspected_object();
		if (object) {
			bool valid = false;
			const Variant fallback = ClassDB::class_get_default_property_value(object->get_class_name(), StringName(path), &valid);
			if (valid) {
				_assign_property(StringName(path), fallback);
			}
		}
	} else if (cmd == "inspect_into") {
		if (_inspected_object()) {
			inspect_path.push_back(path);
		}
	} else if (cmd == "inspect_back") {
		if (!inspect_path.is_empty()) {
			inspect_path.resize(inspect_path.size() - 1);
		}
	} else if (cmd == "control_set") {
		Control *control = Object::cast_to<Control>(_object_from(path));
		const String text = p_command.get("text", value);
		if (control) {
			if (OptionButton *option = Object::cast_to<OptionButton>(control)) {
				const int index = text.to_int();
				option->select(index);
				option->emit_signal(SNAME("item_selected"), index);
			} else if (CheckButton *check = Object::cast_to<CheckButton>(control)) {
				const bool state = text == "true";
				check->set_pressed(state);
				check->emit_signal(SNAME("toggled"), state);
			} else if (CheckBox *check = Object::cast_to<CheckBox>(control)) {
				const bool state = text == "true";
				check->set_pressed(state);
				check->emit_signal(SNAME("toggled"), state);
			} else if (SpinBox *spin = Object::cast_to<SpinBox>(control)) {
				spin->set_value(text.to_float());
			} else if (Range *range = Object::cast_to<Range>(control)) {
				range->set_value(text.to_float());
			} else if (LineEdit *line = Object::cast_to<LineEdit>(control)) {
				line->set_text(text);
				line->emit_signal(SNAME("text_submitted"), text);
			} else if (ItemList *list = Object::cast_to<ItemList>(control)) {
				const int index = text.to_int();
				list->deselect_all();
				if (index >= 0 && index < list->get_item_count()) {
					list->select(index);
					list->emit_signal(SNAME("item_selected"), index);
				}
			} else if (Tree *tree = Object::cast_to<Tree>(control)) {
				const int index = text.to_int();
				TreeItem *root = tree->get_root();
				TreeItem *item = root ? root->get_first_child() : nullptr;
				for (int i = 0; item && i < index; i++) {
					item = item->get_next();
				}
				if (item) {
					tree->set_selected(item);
					tree->emit_signal(SNAME("item_selected"));
				}
			}
		}
	} else if (cmd == "res_options") {
		const String hint = p_command.get("hint", "Resource");
		LocalVector<StringName> classes;
		ClassDB::get_inheriters_from_class("Resource", classes);
		classes.push_back("Resource");
		Array types;
		for (const StringName &name : classes) {
			if (_class_matches(name, hint) && ClassDB::can_instantiate(name) && ClassDB::get_api_type(name) != ClassDB::API_EDITOR) {
				types.push_back(String(name));
			}
		}
		types.sort();
		Array files;
		_collect_files(EditorFileSystem::get_singleton()->get_filesystem(), hint, files);
		Dictionary event;
		event["type"] = "res_options";
		event["property"] = path;
		event["types"] = types;
		event["files"] = files;
		_emit_event(event);
	} else if (cmd == "res_new") {
		if (ClassDB::is_parent_class(value, "Resource") && ClassDB::can_instantiate(value)) {
			Ref<Resource> resource = Object::cast_to<Resource>(ClassDB::instantiate(value));
			if (resource.is_valid()) {
				_assign_property(StringName(path), resource);
			}
		}
	} else if (cmd == "res_load") {
		Ref<Resource> resource = ResourceLoader::load(value);
		if (resource.is_valid()) {
			_assign_property(StringName(path), resource);
		}
	} else if (cmd == "res_clear") {
		_assign_property(StringName(path), Ref<Resource>());
	} else if (cmd == "set_node_ref") {
		_assign_property(StringName(path), _find_node(value));
	} else if (cmd == "set_node_path") {
		Node *from = _selected_node();
		Node *to = _find_node(value);
		if (from && to) {
			_assign_property(StringName(path), from->get_path_to(to));
		}
	} else if (cmd == "attach_script") {
		Node *node = _selected_node();
		if (!node || !FileAccess::exists(value)) {
			return;
		}
		EditorFileSystem::get_singleton()->update_file(value);
		Ref<Resource> script = ResourceLoader::load(value);
		if (script.is_null()) {
			return;
		}
		undo_redo->create_action("Anexar script");
		undo_redo->add_do_method(node, "set_script", script);
		undo_redo->add_undo_method(node, "set_script", node->get_script());
		undo_redo->commit_action();
	} else if (cmd == "check") {
		ScriptLanguage *language = ScriptServer::get_language_for_extension("gd");
		if (!language) {
			return;
		}
		List<ScriptLanguage::ScriptError> errors;
		language->validate(p_command.get("code", ""), value, nullptr, &errors);
		Array items;
		for (const ScriptLanguage::ScriptError &error : errors) {
			Dictionary item;
			item["line"] = error.line;
			item["column"] = error.column;
			item["message"] = error.message;
			items.push_back(item);
		}
		Dictionary event;
		event["type"] = "check";
		event["path"] = value;
		event["items"] = items;
		_emit_event(event);
	} else if (cmd == "complete") {
		ScriptLanguage *language = ScriptServer::get_language_for_extension("gd");
		if (!language) {
			return;
		}
		// A interface manda o código dividido no cursor; a engine espera o marcador 0xFFFF.
		const String code = String(p_command.get("code", "")) + String::chr(0xFFFF) + String(p_command.get("after", ""));
		List<ScriptLanguage::CodeCompletionOption> options;
		bool forced = false;
		String call_hint;
		language->complete_code(code, value, _selected_node() ? _selected_node() : root, &options, forced, call_hint);
		Array items;
		Array rich;
		for (const ScriptLanguage::CodeCompletionOption &option : options) {
			if (items.size() >= 400) {
				break;
			}
			items.push_back(option.insert_text);
			Dictionary entry;
			entry["display"] = option.display;
			entry["insert"] = option.insert_text;
			entry["kind"] = int(option.kind);
			entry["location"] = int(option.location);
			rich.push_back(entry);
		}
		Dictionary event;
		event["type"] = "complete";
		event["path"] = value;
		event["items"] = items;
		event["options"] = rich;
		event["forced"] = forced;
		event["call_hint"] = call_hint;
		_emit_event(event);
	} else if (cmd == "script_saved") {
		EditorFileSystem::get_singleton()->update_file(value);
		Ref<Script> script = ResourceLoader::load(value);
		if (script.is_valid()) {
			script->reload_from_file();
			script->reload(true);
		}
		if (ScriptEditor::get_singleton()) {
			ScriptEditor::get_singleton()->reload_scripts();
		}
	} else if (cmd == "reset_icons") {
		sent_icons.clear();
	} else if (cmd == "file_create_dir") {
		const String target = ProjectSettings::get_singleton()->globalize_path(value);
		if (DirAccess::make_dir_recursive_absolute(target) == OK) {
			EditorFileSystem::get_singleton()->scan_changes();
		}
	} else if (cmd == "file_rename") {
		const String from = ProjectSettings::get_singleton()->globalize_path(value);
		const String to = ProjectSettings::get_singleton()->globalize_path(path);
		if (DirAccess::rename_absolute(from, to) == OK) {
			EditorFileSystem::get_singleton()->scan_changes();
		}
	} else if (cmd == "file_delete") {
		const String target = ProjectSettings::get_singleton()->globalize_path(value);
		if (DirAccess::remove_absolute(target) == OK) {
			EditorFileSystem::get_singleton()->scan_changes();
		}
	} else if (cmd == "read_file") {
		if (FileAccess::exists(value)) {
			Dictionary event;
			event["type"] = "file_content";
			event["path"] = value;
			event["text"] = FileAccess::get_file_as_string(value);
			_emit_event(event);
		}
	} else if (cmd == "write_file") {
		const String code = String(p_command.get("code", ""));
		Ref<FileAccess> file = FileAccess::open(value, FileAccess::WRITE);
		if (file.is_valid()) {
			file->store_string(code);
			file->close();
			EditorFileSystem::get_singleton()->update_file(value);
			if (value.get_extension().to_lower() == "gd") {
				Ref<Script> script = ResourceLoader::load(value);
				if (script.is_valid()) {
					script->reload_from_file();
					script->reload(true);
				}
			}
			Dictionary event;
			event["type"] = "file_written";
			event["path"] = value;
			event["text"] = code;
			_emit_event(event);
		}
	} else if (cmd == "scripts") {
		Array files;
		_collect_files(EditorFileSystem::get_singleton()->get_filesystem(), "Script", files);
		files.sort();
		Dictionary event;
		event["type"] = "scripts";
		event["items"] = files;
		_emit_event(event);
	} else if (cmd == "files") {
		String dir = value.strip_edges();
		if (dir.is_empty()) {
			dir = "res://";
		}
		if (!dir.begins_with("res://")) {
			dir = "res://" + dir.trim_prefix("/");
		}
		if (dir.length() > 6 && dir.ends_with("/")) {
			dir = dir.substr(0, dir.length() - 1);
		}
		Array dirs;
		Array items;
		Ref<DirAccess> da = DirAccess::open(dir);
		if (da.is_valid()) {
			da->list_dir_begin();
			String entry = da->get_next();
			while (!entry.is_empty()) {
				if (!entry.begins_with(".")) {
					const String full = dir.path_join(entry);
					if (da->current_is_dir()) {
						dirs.push_back(full);
					} else if (!entry.ends_with(".import") && !entry.ends_with(".uid")) {
						items.push_back(full);
					}
				}
				entry = da->get_next();
			}
			da->list_dir_end();
		}
		dirs.sort();
		items.sort();
		Dictionary event;
		event["type"] = "files";
		event["path"] = dir;
		event["dirs"] = dirs;
		event["items"] = items;
		_emit_event(event);
	} else if (cmd == "icons") {
		// Ícones oficiais do tema da Godot, por nome ("theme") ou pela classe, subindo a herança ("class").
		const bool by_class = String(p_command.get("kind", "theme")) == "class";
		Ref<Theme> theme = editor->get_editor_theme();
		Dictionary map;
		for (const String &raw_name : value.split(",", false)) {
			const String name = raw_name.strip_edges();
			if (theme.is_null() || name.is_empty()) {
				continue;
			}
			StringName current = StringName(name);
			while (current != StringName() && !theme->has_icon(current, SNAME("EditorIcons"))) {
				current = by_class ? ClassDB::get_parent_class(current) : StringName();
			}
			if (current == StringName()) {
				continue;
			}
			const String key = _icon_key(theme->get_icon(current, SNAME("EditorIcons")), true);
			if (!key.is_empty()) {
				map[name] = key;
			}
		}
		Dictionary event;
		event["type"] = "icons";
		event["map"] = map;
		_emit_event(event);
	} else if (cmd == "exit") {
		_close_panel();
		editor->save_all_scenes();
		host->call("closeRequested");
	} else if (cmd == "rescan") {
		EditorFileSystem::get_singleton()->scan_changes();
	}
}

String EditorMobileBridge::_build_state() {
	EditorNode *editor = EditorNode::get_singleton();
	Dictionary state;
	state["ready"] = true;
	state["project"] = ProjectSettings::get_singleton()->get_resource_path();
	state["name"] = String(GLOBAL_GET("application/config/name"));
	state["playing"] = EditorInterface::get_singleton()->is_playing_scene();
	EditorPlugin *plugin = EditorNode::get_editor_main_screen()->get_selected_plugin();
	state["screen"] = plugin ? plugin->get_plugin_name() : String();

	Window *dialog = _top_dialog();
	state["dialog"] = dialog ? (dialog->get_title().is_empty() ? String("Godot") : dialog->atr(dialog->get_title())) : String();
	state["panel"] = panel_title;

	Node *root = editor->get_edited_scene();
	state["scene"] = root ? root->get_scene_file_path() : String();

	EditorData &data = EditorNode::get_editor_data();
	Array tabs;
	for (int i = 0; i < data.get_edited_scene_count(); i++) {
		Dictionary tab;
		tab["title"] = data.get_scene_title(i);
		tab["current"] = i == data.get_edited_scene();
		tabs.push_back(tab);
	}
	state["tabs"] = tabs;

	const List<Node *> selection = editor->get_editor_selection()->get_full_selected_node_list();
	Array nodes;
	if (root) {
		_collect_tree(root, root, 0, selection, nodes);
	}
	state["nodes"] = nodes;

	Array toolbar;
	Control *toolbar_root = _toolbar_root();
	if (toolbar_root) {
		_collect_toolbar(toolbar_root, toolbar);
	}
	state["toolbar"] = toolbar;

	Node *selected = _selected_node();
	state["selected"] = selected ? _id_of(selected) : String();
	Object *inspected = _inspected_object();
	state["inspected"] = inspected ? inspected->get_class() : String();
	state["depth"] = inspect_path.size();
	state["properties"] = inspected ? _build_properties(inspected) : Array();
	return JSON::stringify(state);
}

void EditorMobileBridge::_notification(int p_what) {
	if (p_what != NOTIFICATION_PROCESS || !host) {
		return;
	}
	EditorNode *editor = EditorNode::get_singleton();
	if (!configured) {
		configured = true;
		// No celular o jogo abre sozinho em tela cheia, sem janela flutuante.
		EditorSettings::get_singleton()->set_setting("run/window_placement/android_window", 1);
		EditorSettings::get_singleton()->set_setting("run/window_placement/game_embed_mode", -1);
	}

	_hook_runtime_errors();

	// Comandos são lidos sempre, mesmo durante importação/troca de cena,
	// para a interface nunca parecer travada.
	for (int i = 0; i < 8; i++) {
		const String raw = host->call("pollCommand");
		if (raw.is_empty()) {
			break;
		}
		const Variant parsed = JSON::parse_string(raw);
		if (parsed.get_type() == Variant::DICTIONARY) {
			_run_command(parsed);
			// Qualquer comando invalida o cache para refletir o resultado.
			last_signature = String();
			force_elapsed = 1.0;
			elapsed = 1.0;
		}
	}

	elapsed += get_process_delta_time();
	if (elapsed < 0.25) {
		return;
	}
	elapsed = 0.0;
	force_elapsed += 0.25;

	const bool busy = editor->is_changing_scene() || EditorFileSystem::get_singleton()->is_scanning() || EditorFileSystem::get_singleton()->is_importing();
	if (busy) {
		return;
	}

	// Só remonta o estado quando algo relevante muda; força uma atualização
	// completa pelo menos a cada segundo para capturar valores do inspetor.
	const String signature = _state_signature();
	if (signature == last_signature && force_elapsed < 1.0) {
		return;
	}
	last_signature = signature;
	force_elapsed = 0.0;

	_hide_desktop_ui();
	Window *dialog = _top_dialog();
	if (dialog) {
		_fit_dialog(dialog);
	}
	const String state = _build_state();
	if (state != last_state) {
		last_state = state;
		host->call("publishState", state);
	}
}

EditorMobileBridge::EditorMobileBridge() {
	ProjectSettings *settings = ProjectSettings::get_singleton();
	if (settings) {
		if (settings->has_setting(SETTING_OLD_NATIVE_2D)) {
			settings->clear(SETTING_OLD_NATIVE_2D);
		}
		if (!settings->has_setting(SETTING_BETTER_2D)) {
			settings->set_setting(SETTING_BETTER_2D, false);
		}
		PropertyInfo info(Variant::BOOL, StringName(SETTING_BETTER_2D), PROPERTY_HINT_NONE, "", PROPERTY_USAGE_DEFAULT | PROPERTY_USAGE_EDITOR);
		settings->set_custom_property_info(info);
	}
	if (Engine::get_singleton()->has_singleton("GodotMagicBridge")) {
		host = Engine::get_singleton()->get_singleton_object("GodotMagicBridge");
		set_process(true);
		set_process_mode(PROCESS_MODE_ALWAYS);
	}
}

EditorMobileBridge::~EditorMobileBridge() {}

#else

void EditorMobileBridge::_notification(int p_what) {}

EditorMobileBridge::EditorMobileBridge() {}

EditorMobileBridge::~EditorMobileBridge() {}

#endif // ANDROID_ENABLED
