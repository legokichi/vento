// SPDX-FileCopyrightText: 2026 Patrick Gaskin
// SPDX-License-Identifier: MIT

package net.pgaskin.remotedesktop.control.input;

import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.BitSet;

/**
 * The zoom buttons for a physical keyboard and mouse, which have no pinch.
 *
 * <ul>
 * <li><b>Ctrl+Alt+=</b> (or {@code +}, or keypad {@code +}) and
 *     <b>Ctrl+Alt+9</b> (or keypad {@code 9}) zoom in,
 *     <b>Ctrl+Alt+-</b> (or keypad {@code -}) and
 *     <b>Ctrl+Alt+8</b> (or keypad {@code 8}) zoom out, and
 *     <b>Ctrl+Alt+0</b> (or keypad {@code 0}) fits the whole desktop in the
 *     window, or fills the window if it already fits. 9 and 8 are the same
 *     steps as {@code =} and {@code -}, for a keyboard where those two need
 *     Shift.</li>
 * <li><b>Ctrl+Alt+wheel</b> zooms in (away) and out (towards), a step per
 *     notch.</li>
 * <li>The dedicated {@code ZOOM_IN} and {@code ZOOM_OUT} keys need no
 *     modifiers: there is nothing for them to mean at the far end.</li>
 * </ul>
 *
 * <p>Each is one rung of the zoom ladder, as a zoom button is
 * ({@code ARCHITECTURE.md} §1.8); what a step does to the viewport is the
 * host's ({@link Listener}).
 *
 * <p>Checked before {@link PhysicalKeyboard} and {@link PhysicalMouse}, and what
 * is taken here never reaches the far end. Ctrl and Alt themselves still do,
 * since they are pressed before it is known what they are for: the far end sees
 * them go down and up again with nothing in between, which is a no-op on every
 * desktop. A key taken on its press is also taken on its repeats and its
 * release, whatever the modifiers are by then, so the far end never sees half
 * of it.
 */
public final class ZoomKeys {

    public enum Step {
        IN, OUT,
        /** Fit the whole desktop, or fill the window if it already fits. */
        FIT,
    }

    public interface Listener {
        void zoomStep(Step step);
    }

    // Android keycodes, as literals so this class stays testable.
    private static final int KEYCODE_0 = 7;
    private static final int KEYCODE_8 = 15;
    private static final int KEYCODE_9 = 16;
    private static final int KEYCODE_MINUS = 69;
    private static final int KEYCODE_EQUALS = 70;
    private static final int KEYCODE_PLUS = 81;
    private static final int KEYCODE_NUMPAD_0 = 144;
    private static final int KEYCODE_NUMPAD_8 = 152;
    private static final int KEYCODE_NUMPAD_9 = 153;
    private static final int KEYCODE_NUMPAD_SUBTRACT = 156;
    private static final int KEYCODE_NUMPAD_ADD = 157;
    private static final int KEYCODE_ZOOM_IN = 168;
    private static final int KEYCODE_ZOOM_OUT = 169;

    // MetaState bits.
    private static final int META_ALT_ON = 0x02;
    private static final int META_CTRL_ON = 0x1000;
    private static final int META_META_ON = 0x10000;

    private final Listener listener;
    private final BitSet taken = new BitSet(); // keycodes whose press was ours
    private int keyMeta;                       // the modifiers as of the last key event
    private float wheel;                       // notches not yet worth a step

    public ZoomKeys(Listener listener) {
        this.listener = listener;
    }

    /** Ctrl and Alt, and not Super, which the system keeps for its own shortcuts. */
    static boolean chord(int metaState) {
        return (metaState & META_CTRL_ON) != 0 && (metaState & META_ALT_ON) != 0
                && (metaState & META_META_ON) == 0;
    }

    /** The step for a key, or null. Shift is ignored, since {@code +} needs it. */
    static Step step(int keyCode, int metaState) {
        return switch (keyCode) {
            case KEYCODE_ZOOM_IN -> Step.IN;
            case KEYCODE_ZOOM_OUT -> Step.OUT;
            case KEYCODE_EQUALS, KEYCODE_PLUS, KEYCODE_NUMPAD_ADD, KEYCODE_9, KEYCODE_NUMPAD_9 ->
                    chord(metaState) ? Step.IN : null;
            case KEYCODE_MINUS, KEYCODE_NUMPAD_SUBTRACT, KEYCODE_8, KEYCODE_NUMPAD_8 ->
                    chord(metaState) ? Step.OUT : null;
            case KEYCODE_0, KEYCODE_NUMPAD_0 ->
                    chord(metaState) ? Step.FIT : null;
            default -> null;
        };
    }

    /**
     * A key went down. Returns whether it was taken; {@code false} means it is
     * the far end's. A repeat of a taken key is taken without stepping again,
     * since the ladder is short enough that holding the key would run to its
     * end before the user could let go.
     */
    public boolean keyDown(int keyCode, int metaState, int repeat) {
        keyMeta = metaState;
        if (keyCode < 0) {
            return false;
        }
        if (repeat > 0) {
            return taken.get(keyCode);
        }
        final Step s = step(keyCode, metaState);
        if (s == null) {
            return false;
        }
        taken.set(keyCode);
        listener.zoomStep(s);
        return true;
    }

    /** A key went up. Returns whether its press was taken. */
    public boolean keyUp(int keyCode, int metaState) {
        keyMeta = metaState;
        if (keyCode < 0 || !taken.get(keyCode)) {
            return false;
        }
        taken.clear(keyCode);
        return true;
    }

    /**
     * Wheel motion in notches, positive away from the user as Android reports
     * it. Returns whether it was taken, which it is whenever the chord is held,
     * so that a sideways scroll does not reach the far end with Ctrl+Alt held
     * either.
     *
     * <p>The modifiers are the event's own or, failing that, those of the last
     * key event, so the chord does not depend on every path a mouse event can
     * take (captured or not) carrying the keyboard's meta state.
     */
    public boolean scroll(float hscroll, float vscroll, int metaState) {
        if (!chord(metaState) && !chord(keyMeta)) {
            wheel = 0;
            return false;
        }
        // Accumulated, as PhysicalMouse does, so a high-resolution wheel steps
        // once per notch rather than once per event.
        wheel += vscroll;
        while (wheel >= 1) {
            wheel -= 1;
            listener.zoomStep(Step.IN);
        }
        while (wheel <= -1) {
            wheel += 1;
            listener.zoomStep(Step.OUT);
        }
        return true;
    }

    /**
     * Forget everything held: the keyboard has gone away (focus loss), so the
     * releases of the keys taken here, and of the modifiers, will not arrive.
     */
    public void reset() {
        taken.clear();
        keyMeta = 0;
        wheel = 0;
    }

    // ---- the Android adapters ----------------------------------------------

    /** A {@code KeyEvent} from a real keyboard. Returns whether it was taken. */
    public boolean onKeyEvent(KeyEvent ev) {
        return switch (ev.getAction()) {
            case KeyEvent.ACTION_DOWN -> keyDown(ev.getKeyCode(), ev.getMetaState(), ev.getRepeatCount());
            case KeyEvent.ACTION_UP -> keyUp(ev.getKeyCode(), ev.getMetaState());
            default -> false;
        };
    }

    /**
     * A mouse event, captured or not. Only a wheel event can be taken; the
     * caller checks that it is from a mouse.
     */
    public boolean onMotionEvent(MotionEvent ev) {
        if (ev.getActionMasked() != MotionEvent.ACTION_SCROLL) {
            return false;
        }
        return scroll(ev.getAxisValue(MotionEvent.AXIS_HSCROLL),
                ev.getAxisValue(MotionEvent.AXIS_VSCROLL), ev.getMetaState());
    }
}
