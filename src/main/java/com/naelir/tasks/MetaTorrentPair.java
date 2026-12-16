package com.naelir.tasks;

import com.naelir.bt.Torrent;
import com.naelir.dht.Node;

public final class MetaTorrentPair {
    public final Node node;
    public final Torrent torrent;

    public MetaTorrentPair(Node peers, Torrent torrent) {
        this.node = peers;
        this.torrent = torrent;
    }
}
