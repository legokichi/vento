// SPDX-FileCopyrightText: 2026 Patrick Gaskin
// SPDX-License-Identifier: MIT

package net.pgaskin.remotedesktop.control.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The zoom shortcuts: what is taken from the far end, and what it steps. */
public class ZoomKeysTest {

    // Android keycodes.
    private static final int ZERO = 7, EIGHT = 15, NINE = 16, A = 29, MINUS = 69, EQUALS = 70, PLUS = 81;
    private static final int NUMPAD_0 = 144, NUMPAD_8 = 152, NUMPAD_9 = 153, NUMPAD_SUB = 156, NUMPAD_ADD = 157;
    private static final int ZOOM_IN = 168, ZOOM_OUT = 169;

    // MetaState bits.
    private static final int M_SHIFT = 0x1;
    private static final int M_ALT = 0x02 | 0x10;
    private static final int M_CTRL = 0x1000 | 0x2000;
    private static final int M_META = 0x10000;
    private static final int CHORD = M_CTRL | M_ALT;

    private final List<ZoomKeys.Step> steps = new ArrayList<>();
    private final ZoomKeys zk = new ZoomKeys(steps::add);

    @Test
    public void chordSteps() {
        assertTrue(zk.keyDown(EQUALS, CHORD, 0));
        assertTrue(zk.keyUp(EQUALS, CHORD));
        assertTrue(zk.keyDown(PLUS, CHORD | M_SHIFT, 0));
        assertTrue(zk.keyUp(PLUS, CHORD | M_SHIFT));
        assertTrue(zk.keyDown(NUMPAD_ADD, CHORD, 0));
        assertTrue(zk.keyUp(NUMPAD_ADD, CHORD));
        assertTrue(zk.keyDown(NINE, CHORD, 0));
        assertTrue(zk.keyUp(NINE, CHORD));
        assertTrue(zk.keyDown(NUMPAD_9, CHORD, 0));
        assertTrue(zk.keyUp(NUMPAD_9, CHORD));
        assertTrue(zk.keyDown(MINUS, CHORD, 0));
        assertTrue(zk.keyUp(MINUS, CHORD));
        assertTrue(zk.keyDown(NUMPAD_SUB, CHORD, 0));
        assertTrue(zk.keyUp(NUMPAD_SUB, CHORD));
        assertTrue(zk.keyDown(EIGHT, CHORD, 0));
        assertTrue(zk.keyUp(EIGHT, CHORD));
        assertTrue(zk.keyDown(NUMPAD_8, CHORD, 0));
        assertTrue(zk.keyUp(NUMPAD_8, CHORD));
        assertTrue(zk.keyDown(ZERO, CHORD, 0));
        assertTrue(zk.keyUp(ZERO, CHORD));
        assertTrue(zk.keyDown(NUMPAD_0, CHORD, 0));
        assertTrue(zk.keyUp(NUMPAD_0, CHORD));
        assertEquals(List.of(ZoomKeys.Step.IN, ZoomKeys.Step.IN, ZoomKeys.Step.IN,
                ZoomKeys.Step.IN, ZoomKeys.Step.IN,
                ZoomKeys.Step.OUT, ZoomKeys.Step.OUT, ZoomKeys.Step.OUT, ZoomKeys.Step.OUT,
                ZoomKeys.Step.FIT, ZoomKeys.Step.FIT), steps);
    }

    /** Without the whole chord, or with Super, the key is the far end's. */
    @Test
    public void notTheChord() {
        for (int meta : new int[]{0, M_CTRL, M_ALT, M_SHIFT, CHORD | M_META}) {
            assertFalse(zk.keyDown(EQUALS, meta, 0));
            assertFalse(zk.keyUp(EQUALS, meta));
            assertFalse(zk.keyDown(ZERO, meta, 0));
            assertFalse(zk.keyUp(ZERO, meta));
            assertFalse(zk.keyDown(EIGHT, meta, 0));
            assertFalse(zk.keyUp(EIGHT, meta));
            assertFalse(zk.keyDown(NINE, meta, 0));
            assertFalse(zk.keyUp(NINE, meta));
        }
        assertFalse(zk.keyDown(A, CHORD, 0));
        assertFalse(zk.keyUp(A, CHORD));
        assertEquals(List.of(), steps);
    }

    @Test
    public void dedicatedKeysNeedNoChord() {
        assertTrue(zk.keyDown(ZOOM_IN, 0, 0));
        assertTrue(zk.keyUp(ZOOM_IN, 0));
        assertTrue(zk.keyDown(ZOOM_OUT, 0, 0));
        assertTrue(zk.keyUp(ZOOM_OUT, 0));
        assertEquals(List.of(ZoomKeys.Step.IN, ZoomKeys.Step.OUT), steps);
    }

    /** Repeats are taken without stepping; the release is taken after the chord is let go. */
    @Test
    public void takenKeyStaysTaken() {
        assertTrue(zk.keyDown(EQUALS, CHORD, 0));
        assertTrue(zk.keyDown(EQUALS, CHORD, 1));
        assertTrue(zk.keyDown(EQUALS, 0, 2));
        assertTrue(zk.keyUp(EQUALS, 0));
        assertEquals(List.of(ZoomKeys.Step.IN), steps);
        // And it is the far end's again afterwards.
        assertFalse(zk.keyDown(EQUALS, 0, 0));
        assertFalse(zk.keyUp(EQUALS, 0));
    }

    /** A key that went down to the far end stays there when the chord arrives. */
    @Test
    public void farEndKeyStaysThere() {
        assertFalse(zk.keyDown(EQUALS, 0, 0));
        assertFalse(zk.keyDown(EQUALS, CHORD, 1));
        assertFalse(zk.keyUp(EQUALS, CHORD));
        assertEquals(List.of(), steps);
    }

    @Test
    public void wheel() {
        assertFalse(zk.scroll(0, 1, 0));
        assertTrue(zk.scroll(0, 1, CHORD));
        assertTrue(zk.scroll(0, -2, CHORD));
        assertEquals(List.of(ZoomKeys.Step.IN, ZoomKeys.Step.OUT, ZoomKeys.Step.OUT), steps);
    }

    /** A high-resolution wheel steps once per notch, not per event. */
    @Test
    public void wheelAccumulates() {
        for (int i = 0; i < 8; i++) {
            assertTrue(zk.scroll(0, 0.25f, CHORD));
        }
        assertEquals(List.of(ZoomKeys.Step.IN, ZoomKeys.Step.IN), steps);
        // Letting go of the chord drops the remainder.
        zk.scroll(0, 0.5f, CHORD);
        assertFalse(zk.scroll(0, 0.25f, 0));
        zk.scroll(0, 0.5f, CHORD);
        assertEquals(2, steps.size());
    }

    /** A mouse event that does not carry the keyboard's modifiers still sees them. */
    @Test
    public void wheelUsesKeyboardModifiers() {
        // Ctrl then Alt go down: neither is taken, but both are remembered.
        assertFalse(zk.keyDown(113, M_CTRL, 0));
        assertFalse(zk.keyDown(57, CHORD, 0));
        assertTrue(zk.scroll(0, 1, 0));
        assertFalse(zk.keyUp(57, M_CTRL));
        assertFalse(zk.scroll(0, 1, 0));
        assertEquals(List.of(ZoomKeys.Step.IN), steps);
    }

    /** Focus loss: the releases will never come, so nothing is left taken. */
    @Test
    public void reset() {
        assertTrue(zk.keyDown(EQUALS, CHORD, 0));
        zk.reset();
        assertFalse(zk.keyUp(EQUALS, 0));
        assertFalse(zk.keyDown(EQUALS, 0, 1));
        assertFalse(zk.scroll(0, 1, 0));
    }
}
