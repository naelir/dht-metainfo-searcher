package com.naelir.tasks;

import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.bt.BitSpaceDivider;
import com.naelir.dht.Command;
import com.naelir.dht.Converter;
import com.naelir.dht.Data;
import com.naelir.dht.ITask;
import com.naelir.dht.Node;
import com.naelir.utp.UtpClient;

public class FindSampleInfohashesTask implements ITask {
    public static final Logger logger = LogManager.getLogger(FindSampleInfohashesTask.class);
    private Data data;
    private UtpClient client;

    public FindSampleInfohashesTask(UtpClient client, Data data) {
        this.client = client;
        this.data = data;
    }

    @Override
    public boolean resolved() {
        Set<Node> nodes = this.data.table.nodes();
		long count = nodes.stream().filter(e -> e.have(Command.SAMPLE_R)).count();
		boolean completed = nodes.stream().allMatch(e -> e.have(Command.SAMPLE));
        logger.info("sample count {}, nodes count {}", count, nodes.size());
		return count >= data.config.maxNodes || completed;
    }

    @Override
    public void run() {
        try {
            Collection<Node> nodes = this.data.table.nodes();
            int step = data.config.hashesStep;
            long touched = this.data.table.nodes().stream().filter(e -> e.have(Command.SAMPLE)).count();
            int stepsLeft = (int) ((data.config.maxNodes - touched) / step);
            if (stepsLeft > 0) {
                ByteBuffer next = BitSpaceDivider.next(data.config.bitspaceParts, data.myself, data.target, stepsLeft);
                logger.info("next target {}", Converter.toHex(next.array()));
                data.target(next);
            }
            for (Node node : nodes) {
                if (step < 0) {
                    break;
                }
                if (node.have(Command.SAMPLE) == false) {
                    step--;
                    this.client.sendSampleInfohashes(this.data.myself, this.data.target, node);
                }
            }
        } catch (Exception e) {
            logger.error(e.getMessage(), e);
        }
    }
}
