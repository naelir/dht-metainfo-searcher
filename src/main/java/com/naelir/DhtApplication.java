package com.naelir;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.bt.BitSpaceDivider;
import com.naelir.bt.BtTcpClient;
import com.naelir.bt.Entry;
import com.naelir.db.EntryRepository;
import com.naelir.db.MongoEntryRepository;
import com.naelir.db.NullEntryRepository;
import com.naelir.dht.Converter;
import com.naelir.dht.Data;
import com.naelir.dht.DhtResponseResolver;
import com.naelir.dht.Node;
import com.naelir.dht.SavedCompactInfo;
import com.naelir.dht.UdpOnDataListener;
import com.naelir.fs.FileDB;
import com.naelir.fs.FileLocationDb;
import com.naelir.fs.IFileDB;
import com.naelir.fs.ILocationDb;
import com.naelir.fs.SavedCompactInfoFileManager;
import com.naelir.fs.SqliteFileDB;
import com.naelir.tasks.NodeMaintainer;
import com.naelir.tasks.ClearRoutingTableTask;
import com.naelir.tasks.TcpTorrentResolverTask;
import com.naelir.tasks.UdpTorrentResolverTask;
import com.naelir.tracker.TrackerOnDataListener;
import com.naelir.tracker.TrackerUdpManager;
import com.naelir.utp.InboundHandler;
import com.naelir.utp.UTPManager;
import com.naelir.utp.UtpClient;
import com.naelir.utp.UtpOnDataListener;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.ChannelOption;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.util.concurrent.DefaultThreadFactory;

public final class DhtApplication implements Runnable {
    static final Logger logger = LogManager.getLogger(DhtApplication.class);

    public static void main(String[] args) throws Exception {
        Config arguments = Config.parse(args);
        logger.info("Starting with {}", arguments);

        new DhtApplication(arguments).run();
    }

    private final Config config;
    private final Semaphore semaphore;

    public DhtApplication(Config args) {
        this.config = args;
        this.semaphore = new Semaphore(0);
    }

    @Override
    public void run() {
        try {
            ExecutorService executor = Executors.newSingleThreadExecutor(new DefaultThreadFactory("executor"));
            ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(new DefaultThreadFactory("scheduler"));

            BigInteger to = this.config.to != null
                    ? new BigInteger(1, Converter.toArray(this.config.to))
                    : BigInteger.ONE.shiftLeft(160).subtract(BigInteger.ONE);
            BigInteger from = this.config.from != null
                    ? new BigInteger(1, Converter.toArray(this.config.from))
                    : BigInteger.ZERO;
            Queue<ByteBuffer> udpmyselfs = divide(from, to);
            String tcpmyself = Converter.generatePeerID();
            IFileDB fileDB = this.config.localDbFile != null ? new SqliteFileDB(this.config.localDbFile) : FileDB.of();
            
            SavedCompactInfoFileManager peersFm = SavedCompactInfoFileManager.of();
            SavedCompactInfo compactInfo = peersFm.readCompactInfo();
            ILocationDb locationDb = FileLocationDb.INSTANCE;
            EntryRepository repo = config.connectionString != null
                    ? new MongoEntryRepository(config.connectionString, config.db, config.table)
                    : new NullEntryRepository();
            Data data = new Data(udpmyselfs, tcpmyself, fileDB, locationDb, repo, this.config);
            boolean crawl = config.mode < 1;

            if (crawl == false && config.scrapeIn != null) {
                Set<Entry> all = fileDB.readScrape(config.scrapeIn);
                data.scrapeHashes.addAll(all);
                logger.info("loaded {} hashes for scrape", all.size());
            }

            UTPManager utpManager = new UTPManager();
            TrackerUdpManager trackerUdpManager = new TrackerUdpManager(data);
            UtpOnDataListener utp = new UtpOnDataListener(utpManager);
            DhtResponseResolver dht = new DhtResponseResolver(data);
            UdpOnDataListener udp = new UdpOnDataListener(dht);
            TrackerOnDataListener trackerUdp = new TrackerOnDataListener(trackerUdpManager);
            IoHandlerFactory newFactory = NioIoHandler.newFactory();
            DefaultThreadFactory threadFactory = new DefaultThreadFactory("utp-client");
            MultiThreadIoEventLoopGroup group = new MultiThreadIoEventLoopGroup(1, threadFactory, newFactory);
            PooledByteBufAllocator customPooledAllocator = new PooledByteBufAllocator(
                    false,       // preferDirect (use out-of-heap memory)
                    4,          // nHeapArena (number of heap arenas)
                    4,          // nDirectArena (number of direct arenas)
                    8192,       // pageSize
                    6,         // maxOrder
                    1,          // smallCacheSize
                    1,           // normalCacheSize,
                    true
                );
            Bootstrap bootstrap = new Bootstrap()
                    .group(group)
                    .channel(NioDatagramChannel.class)
                    .option(ChannelOption.SO_BROADCAST, false)
                    .option(ChannelOption.ALLOCATOR, customPooledAllocator)
                    .handler(new InboundHandler(utp, udp, trackerUdp));
            // Bind to any available local port
            var channel = bootstrap.bind(0).sync().channel();
            
            logger.info("udp channel bound to {}", channel.localAddress());
            
            try (
                    UtpClient utpClient = new UtpClient(channel, data, utpManager, trackerUdpManager);
                    BtTcpClient tcpClient = new BtTcpClient(data);
            ) {
                NodeMaintainer maintainer = new NodeMaintainer(utpClient, data);
                UdpTorrentResolverTask udpResolverTask = new UdpTorrentResolverTask(utpClient, data);
                TcpTorrentResolverTask tcpResolverTask = new TcpTorrentResolverTask(tcpClient, data);
                List<Node> saved = SavedCompactInfo.nodes(compactInfo);
                logger.info("crawl {}, loaded {} nodes from saved compact info", crawl, saved.size());
                if (crawl) {
                    utpClient.explore(data.myself, saved);
                }

                Runnable tableTask = new ClearRoutingTableTask(data);
                Runnable fileWorkLoader = () -> {
                    while (data.tasks.isEmpty() == false) {
                        Runnable task = data.tasks.poll();
                        if (task != null) {
                            executor.execute(task);
                        }
                    }
                };
                
                scheduler.scheduleAtFixedRate(utpClient::tick, UtpClient.TICK_INTERVAL_MS, UtpClient.TICK_INTERVAL_MS, TimeUnit.MILLISECONDS);
                scheduler.scheduleAtFixedRate(maintainer, 0, config.scheduleInterval, TimeUnit.SECONDS);
                scheduler.scheduleAtFixedRate(udpResolverTask, 0, config.resolverMillis, TimeUnit.MILLISECONDS);
                scheduler.scheduleAtFixedRate(tcpResolverTask, 0, 1000, TimeUnit.MILLISECONDS);
                scheduler.scheduleAtFixedRate(fileWorkLoader, 0, 1000, TimeUnit.MILLISECONDS);
                scheduler.scheduleAtFixedRate(tableTask, 0, 10000, TimeUnit.MILLISECONDS);

                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    logger.info("Received SIGTERM, shutting down");
                    semaphore.release();

                    if (crawl) {
                        List<Node> nodes = data.table.closest(data.myself, 20);
                        peersFm.saveCompactInfo(data.myself, nodes);
                        logger.info("stopped with {}", Converter.toHex(data.myself.array()));
                    }
                }, "dht-shutdown"));
                this.semaphore.acquire();

            } finally {
                fileDB.close();
                data.dbRepo.close();
                scheduler.shutdown();
                executor.shutdown();
                group.shutdownGracefully();
            }
        } catch (Exception e2) {
            logger.error(e2.getMessage(), e2);
        }
    }

    Queue<ByteBuffer> divide(BigInteger from, BigInteger to) {
        List<ByteBuffer> divide = BitSpaceDivider.divide(this.config.bitspaceParts);
        return divide.stream()
                .filter(
                        e -> from.compareTo(new BigInteger(1, e.array())) <= 0 && to.compareTo(new BigInteger(1, e.array())) >= 0
                 )
                .collect(Collectors.toCollection(LinkedList::new));
    }
}