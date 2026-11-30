extends Node2D
## Tahoe Arcade — Godot 4 Lightweight 60 FPS Claw Machine Starter
## Works natively on Android TV (60 FPS GL Compatibility), LG webOS (HTML5 Export), and Desktop.
## Supports TV Remote D-Pad, USB/Bluetooth Gamepad, and Tahoe Deck Pro (via JS bridge when exported to Web).

var claw_x: float = 640.0
var claw_y: float = 150.0
var claw_vx: float = 0.0
var state: String = "idle" # idle | down | up
var score: int = 0
var capsules: Array = []

func _ready() -> void:
	randomize()
	_spawn_capsules()

func _spawn_capsules() -> void:
	capsules.clear()
	var colors := [
		Color("#a8ff1a"), Color("#ec4899"), Color("#2563eb"),
		Color("#eab308"), Color("#f8fafc"), Color("#fb923c"), Color("#8b5cf6")
	]
	for i in range(28):
		var row := i / 10
		var col := i % 10
		capsules.append({
			"pos": Vector2(180.0 + col * 100.0 + randf_range(-16.0, 16.0), 620.0 - row * 56.0),
			"r": 32.0,
			"color": colors[i % colors.size()],
			"alive": true
		})

func _process(delta: float) -> void:
	if state == "idle":
		var dir := Input.get_axis("ui_left", "ui_right")
		claw_vx = lerpf(claw_vx, dir * 420.0, 10.0 * delta)
		claw_x = clampf(claw_x + claw_vx * delta, 160.0, 1120.0)
		if Input.is_action_just_pressed("ui_accept"):
			state = "down"
	elif state == "down":
		claw_y += 380.0 * delta
		if claw_y >= 540.0:
			for c in capsules:
				if c["alive"] and c["pos"].distance_to(Vector2(claw_x, claw_y + 28.0)) < 58.0:
					c["alive"] = false
					score += 250
					break
			state = "up"
	elif state == "up":
		claw_y -= 340.0 * delta
		if claw_y <= 150.0:
			claw_y = 150.0
			state = "idle"
	queue_redraw()

func _draw() -> void:
	# Studio pegboard backdrop
	draw_rect(Rect2(0, 0, 1280, 720), Color("#8f99a8"))
	draw_rect(Rect2(0, 560, 1280, 160), Color("#48505e"))
	# Cable & neon-lime claw
	draw_line(Vector2(claw_x, 0), Vector2(claw_x, claw_y), Color("#1e293b"), 4.0)
	draw_rect(Rect2(claw_x - 16, claw_y, 32, 34), Color("#a8ff1a"))
	draw_line(Vector2(claw_x - 12, claw_y + 34), Vector2(claw_x - 28, claw_y + 72), Color("#1e293b"), 6.0)
	draw_line(Vector2(claw_x + 12, claw_y + 34), Vector2(claw_x + 28, claw_y + 72), Color("#1e293b"), 6.0)
	# Glossy capsules
	for c in capsules:
		if c["alive"]:
			draw_circle(c["pos"], c["r"], c["color"])
			draw_circle(c["pos"] + Vector2(-9, -10), 7.0, Color(1, 1, 1, 0.45))
