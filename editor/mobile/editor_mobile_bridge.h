#pragma once

#include "scene/main/node.h"

class Button;
class Control;
class PanelContainer;
class PopupMenu;
class Texture2D;
class Window;

// GodotMagic: liga o editor a interface Jetpack Compose do Android.
class EditorMobileBridge : public Node {
	GDCLASS(EditorMobileBridge, Node);

	Object *host = nullptr;
	double elapsed = 0.0;
	double force_elapsed = 0.0;
	String last_state;
	String last_signature;
	bool configured = false;
	bool runtime_error_hooked = false;
	bool runtime_error_handling = false;

	// Painel nativo original (mantido apenas como fallback de emergência).
	PanelContainer *overlay = nullptr;
	ObjectID panel_dock;
	ObjectID panel_parent;
	int panel_index = 0;
	bool panel_was_visible = false;
	String panel_title;

	Vector<String> inspect_path;
	ObjectID inspect_node;

	HashSet<uint64_t> sent_icons;
	HashSet<uint64_t> sent_scene_textures;

	void _hide_desktop_ui();
	void _run_command(const Dictionary &p_command);
	String _build_state();
	void _emit_event(const Dictionary &p_event);

	String _icon_key(const Ref<Texture2D> &p_icon, bool p_force = false);
	Control *_toolbar_root() const;
	void _collect_toolbar(Node *p_node, Array &r_items);
	PopupMenu *_resolve_menu(const String &p_id, Button **r_owner) const;
	void _send_menu(const String &p_id);

	Object *_inspected_object();
	Array _build_properties(Object *p_object);
	void _set_property(const StringName &p_property, const String &p_text);
	void _assign_property(const StringName &p_property, const Variant &p_value);

	Window *_top_dialog() const;
	void _fit_dialog(Window *p_window);
	void _open_panel(const String &p_id);
	void _close_panel();

	// Painéis extras renderizados inteiramente na interface Compose.
	void _send_history();
	void _send_groups();
	void _send_signals();
	void _send_output();
	void _send_audio();
	void _send_imports();
	void _send_import_info(const String &p_path);
	void _send_animation();
	void _send_animation_detail(const String &p_id, const String &p_animation);
	void _send_animation_position(const String &p_id);
	void _send_node_preview(const String &p_id);
	void _send_frame_info(const String &p_id);
	void _send_tilemap();
	void _send_theme();
	void _send_spriteframes();
	void _send_shader();
	void _send_search(const String &p_query);
	void _send_dock_generic(const String &p_id);
	void _collect_dock_buttons(Node *p_node, Array &r_items);
	void _send_project_settings();
	void _send_project_setting(const String &p_name);
	void _send_scene_2d();
	String _scene_2d_texture(const Ref<Texture2D> &p_texture, Dictionary &r_item);
	void _collect_scene_2d(Node *p_node, const List<Node *> &p_selection, Array &r_items);
	void _hook_runtime_errors();
	void _on_runtime_error(const String &p_message);

	// Assinatura leve para evitar remontar todo o estado a cada quadro.
	String _state_signature();

protected:
	void _notification(int p_what);

public:
	EditorMobileBridge();
	~EditorMobileBridge();
};
