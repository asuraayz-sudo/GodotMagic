#include "editor_mobile_bridge.h"

#ifdef ANDROID_ENABLED

#include "core/config/engine.h"
#include "core/config/project_settings.h"
#include "core/io/file_access.h"
#include "core/io/json.h"
#include "core/io/resource_loader.h"
#include "core/io/resource_saver.h"
#include "core/object/class_db.h"
#include "editor/editor_data.h"
#include "editor/editor_interface.h"
#include "editor/editor_main_screen.h"
#include "editor/editor_node.h"
#include "editor/editor_undo_redo_manager.h"
#include "editor/file_system/editor_file_system.h"
#include "editor/gui/editor_bottom_panel.h"
#include "editor/gui/editor_title_bar.h"
#include "editor/scene/3d/node_3d_editor_plugin.h"
#include "editor/scene/canvas_item_editor_plugin.h"
#include "editor/scene/editor_scene_tabs.h"
#include "editor/settings/editor_settings.h"
#include "scene/resources/packed_scene.h"

static const int MAX_TREE_NODES = 1500;

static void _hide(Control *p_control) {
	if (p_control && p_control->is_visible()) {
		p_control->hide();
	}
}

static Node *_find_node(const String &p_id) {
	Node *root = EditorNode::get_singleton()->get_edited_scene();
	Node *node = Object::cast_to<Node>(ObjectDB::get_instance(ObjectID(p_id.to_int())));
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

static void _collect_tree(Node *p_root, Node *p_node, int p_depth, Array &r_nodes) {
	if (r_nodes.size() >= MAX_TREE_NODES) {
		return;
	}
	Dictionary item;
	item["id"] = itos((int64_t)(uint64_t)p_node->get_instance_id());
	item["name"] = String(p_node->get_name());
	item["type"] = p_node->get_class();
	item["depth"] = p_depth;
	r_nodes.push_back(item);
	for (int i = 0; i < p_node->get_child_count(); i++) {
		Node *child = p_node->get_child(i);
		if (child->get_owner() == p_root) {
			_collect_tree(p_root, child, p_depth + 1, r_nodes);
		}
	}
}

static bool _encode_value(const Variant &p_value, String &r_text) {
	switch (p_value.get_type()) {
		case Variant::BOOL:
		case Variant::INT:
		case Variant::FLOAT:
		case Variant::STRING:
		case Variant::STRING_NAME:
			r_text = p_value.operator String();
			return true;
		case Variant::VECTOR2: {
			Vector2 v = p_value;
			r_text = String::num(v.x) + ", " + String::num(v.y);
			return true;
		}
		case Variant::VECTOR3: {
			Vector3 v = p_value;
			r_text = String::num(v.x) + ", " + String::num(v.y) + ", " + String::num(v.z);
			return true;
		}
		case Variant::COLOR: {
			Color c = p_value;
			r_text = "#" + c.to_html();
			return true;
		}
		default:
			return false;
	}
}

static bool _decode_value(Variant::Type p_type, const String &p_text, Variant &r_value) {
	const String text = p_text.strip_edges();
	switch (p_type) {
		case Variant::BOOL:
			r_value = text == "true";
			return true;
		case Variant::INT:
			if (!text.is_valid_int()) {
				return false;
			}
			r_value = text.to_int();
			return true;
		case Variant::FLOAT:
			if (!text.is_valid_float()) {
				return false;
			}
			r_value = text.to_float();
			return true;
		case Variant::STRING:
			r_value = p_text;
			return true;
		case Variant::STRING_NAME:
			r_value = StringName(p_text);
			return true;
		case Variant::VECTOR2:
		case Variant::VECTOR3: {
			Vector<String> parts = text.split(",");
			const int count = p_type == Variant::VECTOR2 ? 2 : 3;
			if (parts.size() != count) {
				return false;
			}
			for (int i = 0; i < count; i++) {
				if (!parts[i].strip_edges().is_valid_float()) {
					return false;
				}
			}
			if (count == 2) {
				r_value = Vector2(parts[0].strip_edges().to_float(), parts[1].strip_edges().to_float());
			} else {
				r_value = Vector3(parts[0].strip_edges().to_float(), parts[1].strip_edges().to_float(), parts[2].strip_edges().to_float());
			}
			return true;
		}
		case Variant::COLOR:
			if (!Color::html_is_valid(text)) {
				return false;
			}
			r_value = Color::html(text);
			return true;
		default:
			return false;
	}
}

void EditorMobileBridge::_hide_desktop_ui() {
	EditorNode *editor = EditorNode::get_singleton();
	if (!editor->is_distraction_free_mode_enabled()) {
		editor->set_distraction_free_mode(true);
	}
	_hide(Object::cast_to<Control>(EditorNode::get_title_bar()));
	_hide(Object::cast_to<Control>(EditorNode::get_bottom_panel()));
	_hide(Object::cast_to<Control>(EditorSceneTabs::get_singleton()));
	// O primeiro filho de cada editor visual é a barra de ferramentas de desktop.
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
	Node *root = editor->get_edited_scene();

	if (cmd == "screen") {
		editor_interface->set_main_screen_editor(value);
	} else if (cmd == "tool2d") {
		CanvasItemEditor::Tool tool = CanvasItemEditor::TOOL_SELECT;
		if (value == "move") {
			tool = CanvasItemEditor::TOOL_MOVE;
		} else if (value == "rotate") {
			tool = CanvasItemEditor::TOOL_ROTATE;
		} else if (value == "scale") {
			tool = CanvasItemEditor::TOOL_SCALE;
		} else if (value == "pan") {
			tool = CanvasItemEditor::TOOL_PAN;
		}
		CanvasItemEditor::get_singleton()->set_current_tool(tool);
	} else if (cmd == "tool3d") {
		int tool = Node3DEditor::MENU_TOOL_SELECT;
		if (value == "move") {
			tool = Node3DEditor::MENU_TOOL_MOVE;
		} else if (value == "rotate") {
			tool = Node3DEditor::MENU_TOOL_ROTATE;
		} else if (value == "scale") {
			tool = Node3DEditor::MENU_TOOL_SCALE;
		}
		Node3DEditor::get_singleton()->_menu_item_pressed(tool);
	} else if (cmd == "focus") {
		if (value == "3D") {
			Node3DEditor::get_singleton()->get_editor_viewport(0)->focus_selection();
		} else {
			CanvasItemEditor::get_singleton()->focus_selection();
		}
	} else if (cmd == "save") {
		editor->save_all_scenes();
	} else if (cmd == "undo") {
		editor->undo();
	} else if (cmd == "redo") {
		editor->redo();
	} else if (cmd == "play") {
		if (root) {
			editor->save_all_scenes();
			editor_interface->play_current_scene();
		}
	} else if (cmd == "play_project") {
		editor->save_all_scenes();
		if (String(GLOBAL_GET("application/run/main_scene")).is_empty() && root && !root->get_scene_file_path().is_empty()) {
			ProjectSettings::get_singleton()->set_setting("application/run/main_scene", root->get_scene_file_path());
			ProjectSettings::get_singleton()->save();
		}
		editor_interface->play_main_scene();
	} else if (cmd == "stop") {
		editor_interface->stop_playing_scene();
	} else if (cmd == "open") {
		editor->open_scene(value);
	} else if (cmd == "new_scene") {
		const String path = p_command.get("path", "");
		if (!path.begins_with("res://") || FileAccess::exists(path) || !ClassDB::is_parent_class(value, "Node") || !ClassDB::can_instantiate(value)) {
			return;
		}
		Node *node = Object::cast_to<Node>(ClassDB::instantiate(value));
		ERR_FAIL_NULL(node);
		node->set_name(path.get_file().get_basename().to_pascal_case());
		Ref<PackedScene> scene;
		scene.instantiate();
		const Error packed = scene->pack(node);
		memdelete(node);
		if (packed == OK && ResourceSaver::save(scene, path) == OK) {
			EditorFileSystem::get_singleton()->update_file(path);
			editor->open_scene(path);
		}
	} else if (cmd == "select") {
		_select_node(_find_node(value));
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
	} else if (cmd == "delete_node") {
		Node *node = _selected_node();
		if (!node || node == root || node->get_owner() != root) {
			return;
		}
		Node *parent = node->get_parent();
		// Guarda os donos para o desfazer restaurar a subárvore inteira.
		List<Node *> owned;
		node->get_owned_by(root, &owned);
		_select_node(nullptr);
		undo_redo->create_action("Excluir nó");
		undo_redo->add_do_method(parent, "remove_child", node);
		undo_redo->add_undo_method(parent, "add_child", node, true);
		undo_redo->add_undo_method(parent, "move_child", node, node->get_index(false));
		for (Node *E : owned) {
			undo_redo->add_undo_method(E, "set_owner", root);
		}
		undo_redo->add_undo_reference(node);
		undo_redo->commit_action();
	} else if (cmd == "set_property") {
		Node *node = _find_node(p_command.get("node", ""));
		if (!node) {
			return;
		}
		const StringName property = StringName(String(p_command.get("property", "")));
		bool valid = false;
		const Variant old_value = node->get(property, &valid);
		Variant new_value;
		if (!valid || !_decode_value(old_value.get_type(), value, new_value)) {
			return;
		}
		undo_redo->create_action("Alterar propriedade");
		undo_redo->add_do_property(node, property, new_value);
		undo_redo->add_undo_property(node, property, old_value);
		undo_redo->commit_action();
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
	} else if (cmd == "exit") {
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

	Node *root = editor->get_edited_scene();
	state["scene"] = root ? root->get_scene_file_path() : String();
	Array nodes;
	if (root) {
		_collect_tree(root, root, 0, nodes);
	}
	state["nodes"] = nodes;

	Node *selected = _selected_node();
	state["selected"] = selected ? itos((int64_t)(uint64_t)selected->get_instance_id()) : String();
	Array properties;
	if (selected) {
		List<PropertyInfo> list;
		selected->get_property_list(&list);
		for (const PropertyInfo &info : list) {
			if (!(info.usage & PROPERTY_USAGE_EDITOR) || (info.usage & PROPERTY_USAGE_READ_ONLY)) {
				continue;
			}
			String text;
			if (!_encode_value(selected->get(info.name), text)) {
				continue;
			}
			Dictionary item;
			item["name"] = String(info.name);
			item["type"] = Variant::get_type_name(info.type);
			item["value"] = text;
			item["options"] = info.hint == PROPERTY_HINT_ENUM ? info.hint_string : String();
			properties.push_back(item);
		}
	}
	state["properties"] = properties;
	return JSON::stringify(state);
}

void EditorMobileBridge::_notification(int p_what) {
	if (p_what != NOTIFICATION_PROCESS || !host) {
		return;
	}
	EditorNode *editor = EditorNode::get_singleton();
	if (editor->is_changing_scene() || EditorFileSystem::get_singleton()->is_scanning() || EditorFileSystem::get_singleton()->is_importing()) {
		return;
	}
	if (!configured) {
		configured = true;
		// No celular o jogo abre sozinho em tela cheia, sem janela flutuante.
		EditorSettings::get_singleton()->set_setting("run/window_placement/android_window", 1);
		EditorSettings::get_singleton()->set_setting("run/window_placement/game_embed_mode", -1);
	}

	const String raw = host->call("pollCommand");
	if (!raw.is_empty()) {
		const Variant parsed = JSON::parse_string(raw);
		if (parsed.get_type() == Variant::DICTIONARY) {
			_run_command(parsed);
		}
	}

	elapsed += get_process_delta_time();
	if (elapsed < 0.25) {
		return;
	}
	elapsed = 0.0;
	_hide_desktop_ui();
	const String state = _build_state();
	if (state != last_state) {
		last_state = state;
		host->call("publishState", state);
	}
}

EditorMobileBridge::EditorMobileBridge() {
	if (Engine::get_singleton()->has_singleton("GodotMagicBridge")) {
		host = Engine::get_singleton()->get_singleton_object("GodotMagicBridge");
		set_process(true);
		set_process_mode(PROCESS_MODE_ALWAYS);
	}
}

#else

void EditorMobileBridge::_notification(int p_what) {}

EditorMobileBridge::EditorMobileBridge() {}

#endif // ANDROID_ENABLED
