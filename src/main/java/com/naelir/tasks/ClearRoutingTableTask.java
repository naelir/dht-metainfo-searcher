package com.naelir.tasks;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.dht.Data;

public class ClearRoutingTableTask implements Runnable {
    public static final Logger logger = LogManager.getLogger(ClearRoutingTableTask.class);

    private Data data;
    
    public ClearRoutingTableTask(Data data) {
        this.data = data;
    }

    @Override
    public void run() {
        var list = data.table.nodes().stream().filter(e -> e.expired()).toList();
        list.forEach(e -> {
            data.table.remove(e.id());
        });
        logger.info("nodes removed {}", list.size());
    }


}
