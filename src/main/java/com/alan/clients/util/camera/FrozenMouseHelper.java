package com.alan.clients.util.camera;

import com.alan.clients.Client;
import com.alan.clients.newevent.impl.input.MouseLookEvent;
import net.minecraft.util.cb;

/**
 * Source-level equivalent of the 6.9.95 dz mouse-look cancellation event.
 */
public final class FrozenMouseHelper extends cb {
    @Override
    public void atf() {
        super.atf();
        MouseLookEvent event = new MouseLookEvent();
        Client.a.e().d(event);
        if (event.isCancelled()) {
            this.dyD = 0;
            this.dyE = 0;
        }
    }
}
