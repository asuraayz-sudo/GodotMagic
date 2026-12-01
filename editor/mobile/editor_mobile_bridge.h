#pragma once

#include "scene/main/node.h"

// GodotMagic: liga o editor à interface Jetpack Compose do Android.
class EditorMobileBridge : public Node {
	GDCLASS(EditorMobileBridge, Node);

	Object *host = nullptr;
	double elapsed = 0.0;
	String last_state;
	bool configured = false;

	void _hide_desktop_ui();
	void _run_command(const Dictionary &p_command);
	String _build_state();

protected:
	void _notification(int p_what);

public:
	EditorMobileBridge();
};
