"""Remote input control: mouse, keyboard, and virtual gamepad (Xbox 360)."""

from __future__ import annotations

from pynput.mouse import Button as MouseButton, Controller as MouseController
from pynput.keyboard import Key as KeyboardKey, Controller as KeyboardController

try:
    import vgamepad as vgamepad_module  # type: ignore[import-not-found]
    _VGAMEPAD_AVAILABLE = True
except ImportError:
    vgamepad_module = None
    _VGAMEPAD_AVAILABLE = False


class InputController:
    """Executes input commands received from the Android client locally."""

    def __init__(self) -> None:
        self.mouse = MouseController()
        self.keyboard = KeyboardController()
        self.gamepad = None
        if _VGAMEPAD_AVAILABLE and vgamepad_module is not None:
            try:
                self.gamepad = vgamepad_module.VX360Gamepad()
            except Exception:
                self.gamepad = None

    # ------------------------------------------------------------------ #
    # Mouse
    # ------------------------------------------------------------------ #
    def move_mouse(self, x: int, y: int, absolute: bool = True) -> None:
        if absolute:
            self.mouse.position = (int(x), int(y))
        else:
            self.mouse.move(int(x), int(y))

    def click_mouse(
        self,
        button: str,
        pressed: bool,
        x: int | None = None,
        y: int | None = None,
    ) -> None:
        if x is not None and y is not None:
            self.mouse.position = (int(x), int(y))
        if button == "right":
            mouse_button = MouseButton.right
        elif button == "middle":
            mouse_button = MouseButton.middle
        else:
            mouse_button = MouseButton.left
        if pressed:
            self.mouse.press(mouse_button)
        else:
            self.mouse.release(mouse_button)

    def scroll_mouse(self, dx: int, dy: int) -> None:
        self.mouse.scroll(int(dx), int(dy))

    # ------------------------------------------------------------------ #
    # Keyboard
    # ------------------------------------------------------------------ #
    def press_key(self, key: str, modifiers: list[str] | None = None) -> None:
        modifiers = modifiers or []
        for modifier in modifiers:
            self._press_modifier(modifier)
        self._press_single(key)
        for modifier in reversed(modifiers):
            self._release_modifier(modifier)

    def release_key(self, key: str) -> None:
        self._release_single(key)

    def _modifier_key(self, modifier: str):
        mapping = {
            "ctrl": KeyboardKey.ctrl,
            "control": KeyboardKey.ctrl,
            "alt": KeyboardKey.alt,
            "shift": KeyboardKey.shift,
            "cmd": KeyboardKey.cmd,
            "win": KeyboardKey.cmd,
            "windows": KeyboardKey.cmd,
        }
        return mapping.get(modifier.lower())

    def _press_modifier(self, modifier: str) -> None:
        key = self._modifier_key(modifier)
        if key is not None:
            self.keyboard.press(key)

    def _release_modifier(self, modifier: str) -> None:
        key = self._modifier_key(modifier)
        if key is not None:
            self.keyboard.release(key)

    def _press_single(self, key: str) -> None:
        self.keyboard.press(self._resolve_key(key))

    def _release_single(self, key: str) -> None:
        self.keyboard.release(self._resolve_key(key))

    def _resolve_key(self, key: str):
        if len(key) == 1:
            return key
        special = {
            "enter": KeyboardKey.enter,
            "return": KeyboardKey.enter,
            "tab": KeyboardKey.tab,
            "space": KeyboardKey.space,
            "esc": KeyboardKey.esc,
            "escape": KeyboardKey.esc,
            "backspace": KeyboardKey.backspace,
            "delete": KeyboardKey.delete,
            "insert": KeyboardKey.insert,
            "home": KeyboardKey.home,
            "end": KeyboardKey.end,
            "pageup": KeyboardKey.page_up,
            "pagedown": KeyboardKey.page_down,
            "up": KeyboardKey.up,
            "down": KeyboardKey.down,
            "left": KeyboardKey.left,
            "right": KeyboardKey.right,
            "f1": KeyboardKey.f1,
            "f2": KeyboardKey.f2,
            "f3": KeyboardKey.f3,
            "f4": KeyboardKey.f4,
            "f5": KeyboardKey.f5,
            "f6": KeyboardKey.f6,
            "f7": KeyboardKey.f7,
            "f8": KeyboardKey.f8,
            "f9": KeyboardKey.f9,
            "f10": KeyboardKey.f10,
            "f11": KeyboardKey.f11,
            "f12": KeyboardKey.f12,
            "capslock": KeyboardKey.caps_lock,
            "numlock": KeyboardKey.num_lock,
            "scrollock": KeyboardKey.scroll_lock,
            "printscreen": KeyboardKey.print_screen,
            "menu": KeyboardKey.menu,
            "ctrl": KeyboardKey.ctrl,
            "alt": KeyboardKey.alt,
            "shift": KeyboardKey.shift,
            "cmd": KeyboardKey.cmd,
        }
        return special.get(key.lower(), key)

    # ------------------------------------------------------------------ #
    # Virtual gamepad (Xbox 360 via ViGEmBus / vgamepad)
    # ------------------------------------------------------------------ #
    def update_gamepad(self, state: dict) -> None:
        if self.gamepad is None or vgamepad_module is None:
            return
        try:
            left_thumb_x = float(state.get("left_thumb_x", 0.0))
            left_thumb_y = float(state.get("left_thumb_y", 0.0))
            right_thumb_x = float(state.get("right_thumb_x", 0.0))
            right_thumb_y = float(state.get("right_thumb_y", 0.0))
            left_trigger = float(state.get("left_trigger", 0.0))
            right_trigger = float(state.get("right_trigger", 0.0))
            buttons = state.get("buttons", {})
            if not isinstance(buttons, dict):
                buttons = {}

            self.gamepad.left_joystick_float(
                x_value_float=max(-1.0, min(1.0, left_thumb_x)),
                y_value_float=max(-1.0, min(1.0, left_thumb_y)),
            )
            self.gamepad.right_joystick_float(
                x_value_float=max(-1.0, min(1.0, right_thumb_x)),
                y_value_float=max(-1.0, min(1.0, right_thumb_y)),
            )
            self.gamepad.left_trigger_float(value_float=max(0.0, min(1.0, left_trigger)))
            self.gamepad.right_trigger_float(value_float=max(0.0, min(1.0, right_trigger)))

            xusb = vgamepad_module.XUSB_BUTTON
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_A, buttons.get("a", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_B, buttons.get("b", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_X, buttons.get("x", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_Y, buttons.get("y", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_LEFT_SHOULDER, buttons.get("lb", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_RIGHT_SHOULDER, buttons.get("rb", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_BACK, buttons.get("back", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_START, buttons.get("start", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_LEFT_THUMB, buttons.get("left_thumb", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_RIGHT_THUMB, buttons.get("right_thumb", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_DPAD_UP, buttons.get("dpad_up", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_DPAD_DOWN, buttons.get("dpad_down", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_DPAD_LEFT, buttons.get("dpad_left", False))
            self._set_gamepad_button(xusb.XUSB_GAMEPAD_DPAD_RIGHT, buttons.get("dpad_right", False))

            self.gamepad.update()
        except Exception:
            # ViGEmBus may not be installed; silent failure without crashing the server.
            self.gamepad = None

    def _set_gamepad_button(self, button, pressed: bool) -> None:
        if self.gamepad is None:
            return
        if pressed:
            self.gamepad.press_button(button=button)
        else:
            self.gamepad.release_button(button=button)
