package com.naelir.tasks;

import java.util.Collections;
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

public class SaveResultsTask implements ITask {
    public static final Logger logger = LogManager.getLogger(SaveResultsTask.class);
    private Data data;

    public SaveResultsTask(Data data) {
        this.data = data;
    }

    @Override
    public boolean resolved() {
        return true;
    }

    @Override
    public void run() {
        String myself = Converter.toHex(this.data.myself.array());
        int c = 0;
        int u = 0;
        int r = 0;
        int l = 0;
        for (Sample sample : Collections.unmodifiableCollection(this.data.samples.values())) {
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
                int size = sample.peers.size();
                if (size > 0) {
                    if (sample.denied > 0 && sample.denied * 100 / (sample.allowed + sample.denied) >= 75) {
                        c++;
                        Set<String> set = sample.deniedLocations();
                        String lowerCase = StringUtils.join(set, "-").toLowerCase();
                        this.data.fileManager.insert(Entry.ban(lowerCase, hex));
                    } else {
                        u++;
                        this.data.fileManager.insert(Entry.unresolved(hex));
                    }
                } else {
                    l++;
                    if (data.config.trackerUrl == null) {
                        this.data.fileManager.insert(Entry.skip(hex));
                    } else {
                        this.data.fileManager.insert(Entry.lowPeers(hex));
                    }
                }
            }
            logger.debug("{}", sample);
        }
        logger.info("next id is {}, crap {}, resolved {}, low peers {}, not {}", myself, c, r, l, u);

    }
}
