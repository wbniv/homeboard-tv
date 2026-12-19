package com.gathin.tvhome.spake2;

import io.github.muntashirakon.crypto.spake2.Spake2Context;
import io.github.muntashirakon.crypto.spake2.Spake2Role;

/** {@link Spake2} on spake2-java (vendor/spake2-java, LGPL-3.0): the only class that names it. */
final class Spake2Java implements Spake2 {
    private final Spake2Context context;

    Spake2Java(boolean client, byte[] myName, byte[] theirName) {
        context = new Spake2Context(client ? Spake2Role.Alice : Spake2Role.Bob, myName, theirName);
    }

    @Override public byte[] start(byte[] password) { return context.generateMessage(password); }

    @Override public byte[] finish(byte[] theirMessage) { return context.processMessage(theirMessage); }

    @Override public void destroy() { context.destroy(); }
}
