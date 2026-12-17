package com.alan.clients.newevent.impl.input;

import com.alan.clients.newevent.CancellableEvent;

/**
 * Equivalent of the 6.9.95 dz event: cancelling it suppresses this frame's
 * accumulated mouse-look delta.
 */
public final class MouseLookEvent extends CancellableEvent {
}
