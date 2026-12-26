package com.ultikits.plugins.login;

import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.UUID;

/** A player whose connection state can be read, as on Paper. */
public final class ConnectedPlayer extends PlayerMock {
    private boolean connected = true;

    public ConnectedPlayer(ServerMock server, String name) {
        this(server, name, UUID.randomUUID());
    }

    public ConnectedPlayer(ServerMock server, String name, UUID uuid) {
        super(server, name, uuid);
    }

    /** Joins the server under {@code name}. */
    public static ConnectedPlayer join(ServerMock server, String name) {
        var player = new ConnectedPlayer(server, name);
        server.addPlayer(player);
        return player;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    /** The connection has ended: Paper reports that before the quit event and before the last drops. */
    public void connectionEnded() {
        connected = false;
    }
}
