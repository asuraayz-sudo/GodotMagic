package org.godotengine.editor.mobile

import java.io.File

object GodotAssets {
	/** Ícones do tema da Godot usados pela interface. */
	val themeIcons = listOf(
		"Godot", "Logo", "Add", "Remove", "Save", "Play", "Stop", "Pause", "UndoRedo", "Redo",
		"Reload", "Search", "Tools", "ToolSelect", "ToolMove", "ToolRotate", "ToolScale", "ToolPan",
		"ToolAddNode", "Folder", "File", "Script", "EditorInspector", "Filesystem", "PlayScene",
		"PlayRemote", "Node", "2D", "3D", "Lock", "Unlock", "GuiVisibilityVisible", "GuiVisibilityHidden",
		"Close", "ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight", "Duplicate", "ActionCopy",
		"ActionCut", "ActionPaste", "Rename", "Instance", "ScriptCreate", "ScriptExtend",
		"ScriptRemove", "SceneUniqueName", "EditorFileDialog", "AnimationPlayer", "AudioStreamPlayer",
		"WorldEnvironment", "Camera3D", "Camera2D", "GuiTreeArrowDown", "GuiTreeArrowRight",
		"GuiChecked", "GuiUnchecked", "Info", "Warning", "Error", "Debug", "ProjectList", "History",
		"Groups", "Signals", "Import", "Animation", "TileMapLayer", "Theme", "UndoRedo", "Redo",
		"Edit", "New", "CopyNodePath", "Node2D", "Node3D", "EditorDock", "EditorPlugin",
		"PackedScene", "Texture2D", "AudioStream", "FontFile", "ShaderMaterial", "Animation",
		"AnimationTree", "SpriteFrames", "TileSet", "MeshLibrary", "ResourcePreloader", "ProjectSettings",
		"TileMapLayer", "CheckButton", "CheckBox", "MenuButton", "OptionButton", "Label", "Button",
		"GridContainer", "VBoxContainer", "HBoxContainer", "MarginContainer", "PanelContainer",
		"Control", "Timer", "CollisionShape2D", "CollisionShape3D", "CharacterBody2D",
		"CharacterBody3D", "RigidBody2D", "RigidBody3D", "StaticBody2D", "StaticBody3D", "Area2D",
		"Area3D", "Sprite2D", "AnimatedSprite2D", "DirectionalLight3D", "OmniLight3D", "SpotLight3D",
		"MeshInstance3D", "ColorRect", "TextureRect", "Server", "Copy", "Output", "SpinBox",
	)

	fun fileIcon(file: File): String {
		if (file.isDirectory) return "Folder"
		return when (file.extension.lowercase()) {
			"tscn", "scn" -> "PackedScene"
			"gd" -> "Script"
			"gdshader", "shader", "shaderinc" -> "ShaderMaterial"
			"png", "jpg", "jpeg", "webp", "svg", "bmp", "tga" -> "Texture2D"
			"wav", "ogg", "mp3" -> "AudioStream"
			"ttf", "otf" -> "FontFile"
			"anim" -> "Animation"
			else -> "File"
		}
	}

	fun isTextFile(file: File): Boolean = file.extension.lowercase() in setOf(
		"gd", "gdshader", "shader", "shaderinc", "txt", "md", "json", "cfg", "godot", "tres", "tscn",
	)

	fun isSceneFile(file: File): Boolean = file.extension.lowercase() in setOf("tscn", "scn")

	fun isScriptFile(file: File): Boolean = file.extension.lowercase() in setOf("gd", "gdshader", "shader")

	fun resPath(project: String, file: File): String {
		val root = File(project)
		return runCatching {
			"res://" + file.relativeTo(root).invariantSeparatorsPath
		}.getOrDefault("res://" + file.name)
	}
}
