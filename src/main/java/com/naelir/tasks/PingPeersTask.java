package com.naelir.tasks;

import java.util.Collection;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.dht.Command;
import com.naelir.dht.Data;
import com.naelir.dht.ITask;
import com.naelir.dht.Node;
import com.naelir.utp.UtpClient;

public class PingPeersTask implements ITask {
    public static final Logger logger = LogManager.getLogger(PingPeersTask.class);
    private Data data;
    private UtpClient client;

    public PingPeersTask(UtpClient client, Data data) {
        this.client = client;
        this.data = data;
    }

    @Override
    public boolean resolved() {
        return this.data.samples.values().stream().allMatch(sample -> sample.peers.stream().allMatch(node -> node.have(Command.PING)));
    }

    @Override
    public void run() {
        try {
            Collection<Sample> samples = this.data.samples.values();
            int step = this.data.config.hashesStep;

            int i = 0;
            for (Sample sample : samples) {
                for (Node node : sample.peers) {
                    if (step <= 0) {
                        break;
                    }
                    if (node.have(Command.PING) == false) {
                        i++;
                        step--;
                        this.client.sendPing(this.data.myself, node);
                    }
                }
            }
            logger.info("ping: to {} nodes", i);
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
        }
    }
}
