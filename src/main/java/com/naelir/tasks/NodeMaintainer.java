package com.naelir.tasks;

import java.util.Deque;
import java.util.LinkedList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.dht.Data;
import com.naelir.dht.ITask;
import com.naelir.dht.Node;
import com.naelir.utp.UtpClient;

public class NodeMaintainer implements Runnable {
    public static final Logger logger = LogManager.getLogger(NodeMaintainer.class);

    private Deque<ITask> tasks;
    private Data data;
    private UtpClient client;

    public NodeMaintainer(UtpClient client, Data data) {
        this.client = client;
        this.tasks = new LinkedList<>();
        this.data = data;
    }

    @Override
    public void run() {
        if (this.data.udptasks.size() > 10)
            return;
        if (this.data.tcptasks.size() > 10)
            return;
        ITask poll = tasks.poll();
        if (poll != null) {
            try {
                poll.run();
                if (poll.resolved()) {
                    logger.info("task {} resolved", poll.getClass().getSimpleName());
                } else {
                    tasks.addFirst(poll);
                }
            } catch (Exception e) {
                logger.error("task {} failed, will retry next tick: {}", poll.getClass().getSimpleName(),
                        e.getMessage(), e);
            }
        } else {
            tasks = tasks(data, client);
        }
    }
    


    Deque<ITask> tasks(Data data, UtpClient client) {
        Deque<ITask> tasks = new LinkedList<>();
        if (data.config.mode == 0) {// normal search rotation
            tasks.offer(new FindNodeTask(client, data));
            tasks.offer(new FindSampleInfohashesTask(client, data));
            tasks.offer(new ScrapeSamplesTask(data));

            tasks.offer(new ScrapeTask(client, data));
            tasks.offer(new WaitScrapeTask(data));
            tasks.offer(new FilterSamplesTask(data));
            GetPeersTask gpt = new GetPeersTask(client, data);
            PingPeersTask ppt = new PingPeersTask(client, data);
            CreateMetaTask ct = new CreateMetaTask(data);
            tasks.offer(new ITask() {
                @Override
                public boolean resolved() {
                    return gpt.resolved() && ppt.resolved() && ct.resolved();
                }

                @Override
                public void run() {
                    gpt.run();
                    ppt.run();
                    ct.run();
                }
            });

            tasks.offer(new NextIdTask(data));
            tasks.offer(new ITask() {
                
                @Override
                public void run() {
                    List<Node> nodes = data.table.closest(data.myself, 20);
                    data.hashes.clear();
                    data.samples.clear();
                    data.forUpdate.clear();
                    data.forRemoval.clear();
                    data.table.clear();
                    data.stats.clear();
                    for (Node node : nodes) {
                        try {
                            client.sendFindNode(data.myself, data.myself, node);
                        } catch (Exception e1) {
                            logger.error(e1.getMessage(), e1);
                        }
                    }
                }
                
                @Override
                public boolean resolved() {
                    return true;
                }
            });
        } else if (data.config.mode == 1) {// rotate old torrents
            tasks.offer(new FindNodeTask(client, data));
            tasks.offer(new PingTableTask(client, data));
            tasks.offer(new FilterRoutingTableTask(data));
            
            tasks.offer(new LoadLowPeersHashesTask(data));
            GetPeersTask gpt = new GetPeersTask(client, data);
            PingPeersTask ppt = new PingPeersTask(client, data);
            CreateMetaTask ct = new CreateMetaTask(data);
            tasks.offer(new ITask() {
                @Override
                public boolean resolved() {
                    return gpt.resolved() && ppt.resolved() && ct.resolved();
                }

                @Override
                public void run() {
                    gpt.run();
                    ppt.run();
                    ct.run();
                }
            });
            tasks.offer(new NextIdTask(data));
            tasks.offer(new ITask() {
                
                @Override
                public void run() {
                    List<Node> nodes = data.table.closest(data.myself, 20);
                    data.table.clear();
                    data.stats.clear();
                    for (Node node : nodes) {
                        try {
                            client.sendFindNode(data.myself, data.myself, node);
                        } catch (Exception e1) {
                            logger.error(e1.getMessage(), e1);
                        }
                    }
                }
                
                @Override
                public boolean resolved() {
                    return true;
                }
            });
        } else if (data.config.mode == 2) { // scrape
            tasks.offer(new CreateScrapeHashesTask(data));
            tasks.offer(new ScrapeTask(client, data));
            tasks.offer(new WaitScrapeTask(data));
            tasks.offer(new UpdateSeenTorrentsTask(data));
        }
        return tasks;
    }
}
