#pragma once

#include "scene/main/node.h"

class Button;
class Control;
class PanelContainer;
class PopupMenu;
class Texture2D;
class Window;

// GodotMagic: liga o editor à interface Jetpack Compose do Android.
class EditorMobileBridge : public Node {
	GDCLASS(EditorMobileBridge, Node);

	Object *host = nullptr;
	double elapsed = 0.0;
	String last_state;
	bool configured = false;

	// Painel original da Godot mostrado em tela cheia.
	PanelContainer *overlay = nullptr;
	ObjectID panel_dock;
	ObjectID panel_parent;
	int panel_index = 0;
	bool panel_was_visible = false;
	String panel_title;

	// Sub-recurso aberto no inspetor, a partir do nó selecionado.
	Vector<String> inspect_path;
	ObjectID inspect_node;

	HashSet<uint64_t> sent_icons;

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

protected:
	void _notification(int p_what);

public:
	EditorMobileBridge();
};
