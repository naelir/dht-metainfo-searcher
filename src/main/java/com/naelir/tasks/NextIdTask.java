package com.naelir.tasks;

import java.nio.ByteBuffer;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.bt.Entry;
import com.naelir.bt.NameFilter;
import com.naelir.bt.TorrentMeta;
import com.naelir.dht.Converter;
import com.naelir.dht.Data;
import com.naelir.dht.ITask;

public class NextIdTask implements ITask {
    public static final Logger logger = LogManager.getLogger(NextIdTask.class);
    private Data data;
    private ByteBuffer nextId;

    public NextIdTask(Data data) {
        this.data = data;
    }

    @Override
    public boolean resolved() {
        return true;
    }

    @Override
    public void run() {
        this.nextId = this.data.rotate();
        String myself = Converter.toHex(this.nextId.array());
        int j = 0;
        int k = 0;
        int r = 0;
        for (Sample sample : this.data.samples.values()) {
            TorrentMeta meta = sample.torrent.meta();
            String hex = sample.torrent.infoHash();

            if (meta != null) {
                r++;
                Entry entry = TorrentMeta.toEntry(hex, meta);
                this.data.fileManager.insert(entry);
                boolean fine = NameFilter.fine(meta);
                if (fine) {
                    entry.peers = sample != null ? sample.peers().size() : 1;
                    this.data.fileManager.fine(entry);
                    this.data.dbRepo.insert(entry);
                }
            } else {
                if (sample.denied > 0 && sample.peers.size() == 0) {
                    j++;
                    Set<String> set = sample.deniedLocations();
                    String lowerCase = StringUtils.join(set, "-").toLowerCase();
                    this.data.fileManager.insert(Entry.ban(lowerCase, hex));
                } else if (sample.peers.size() == 0) {
                    k++;
                    if (data.config.mode == 1) {
                        this.data.fileManager.insert(Entry.lowPeersFinal(hex));
                    } else {
                        this.data.fileManager.insert(Entry.lowPeers(hex));
                    }
                } else {
                    k++;
                    this.data.fileManager.insert(Entry.unresolved(hex));
                }
            }
            logger.debug("{}", sample);
        }
        logger.info("next id is {}, crap {}, resolved {}, not {}", myself, j, r, k);

    }
}
