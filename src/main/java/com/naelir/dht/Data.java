package com.naelir.dht;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.LinkedBlockingQueue;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.naelir.Config;
import com.naelir.bt.Entry;
import com.naelir.db.EntryRepository;
import com.naelir.fs.IFileDB;
import com.naelir.fs.ILocationDb;
import com.naelir.tasks.MetaTorrentPair;
import com.naelir.tasks.Sample;

public class Data {
    public ByteBuffer myself;
    public ByteBuffer target;
    public final RoutingTable table;
    
    public final Cache<ByteBuffer, IRequest> requestsSent;
    public final Map<String, Sample> samples;
    public final Queue<Sample> getPeersQueue;
    public final Queue<MetaTorrentPair> udptasks;
    public final Cache<ByteBuffer, Node> tokensSent;
    public final Cache<ByteBuffer, Node> tokensReceived;
    public final String tcpmyself;
    public final IFileDB fileManager;
    public final Queue<ByteBuffer> udpIds;
    public final Config config;
    public final EntryRepository dbRepo;
    public final Deque<MetaTorrentPair> tcptasks;
    public final Set<Entry> forUpdate;
    public final Set<Entry> forRemoval;
    public final Queue<Entry> scrapeHashes;
    public final Set<Entry> hashes;
    public final ILocationDb locationDb;
    public final Stats stats;

    public final Queue<Runnable> tasks = new LinkedBlockingQueue<>(1000);

    public Data(Queue<ByteBuffer> udpIds, String tcpmyself, IFileDB fm, ILocationDb locationDb, EntryRepository repo, Config arguments) {
        this.udpIds = udpIds;
        this.myself = udpIds.poll();
        this.target = myself;
        this.tcpmyself = tcpmyself;
        this.locationDb = locationDb;
        this.config = arguments;
        this.fileManager = fm;
        this.dbRepo = repo;
        this.hashes = new HashSet<>();

        this.requestsSent = CacheBuilder.newBuilder().expireAfterWrite(Duration.ofMinutes(2)).build();
        this.samples = Collections.synchronizedMap(new TreeMap<>());
        this.tokensSent = CacheBuilder.newBuilder().expireAfterWrite(Duration.ofMinutes(10)).build();
        this.tokensReceived = CacheBuilder.newBuilder().expireAfterWrite(Duration.ofMinutes(10)).build();
        this.table = new RoutingTable();
        this.udptasks = new LinkedBlockingQueue<>(5000);
        this.getPeersQueue = new LinkedBlockingQueue<>(5000);
        this.tcptasks = new LinkedBlockingDeque<>(5000);
        this.forUpdate = new HashSet<>();
        this.forRemoval = new HashSet<>();
        this.scrapeHashes = new LinkedList<>();
        this.stats = new Stats();
    }

    public ByteBuffer rotate() {
        this.myself = this.udpIds.poll();
        this.target = myself;
        this.udpIds.offer(this.myself);
        return this.myself;
    }
    
    public void target(ByteBuffer target) {
        this.target = target;
    }
}
