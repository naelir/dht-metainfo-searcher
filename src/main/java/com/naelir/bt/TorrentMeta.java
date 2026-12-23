package com.naelir.bt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.cdefgah.bencoder4j.model.BencodedByteSequence;
import com.github.cdefgah.bencoder4j.model.BencodedDictionary;
import com.github.cdefgah.bencoder4j.model.BencodedInteger;
import com.github.cdefgah.bencoder4j.model.BencodedList;
import com.github.cdefgah.bencoder4j.model.BencodedObject;
import com.naelir.bt.messages.BtKeys;
import com.naelir.dht.BDecoder;

public class TorrentMeta {
    public static final Logger logger = LogManager.getLogger(TorrentMeta.class);
    public static final byte[] PIECES = new byte[] { 54, 58, 112, 105, 101, 99, 101, 115 };
    public static final byte[] EE = new byte[] { 101, 101 };
    public static final byte[] BYTE20 = new byte[] { 20, 1 };

    private static int indexOf(byte[] parent, byte[] child, int position) {
        for (int i = position; i < parent.length - child.length + 1; ++i) {
            boolean found = true;
            for (int j = 0; j < child.length; ++j) {
                if (parent[i + j] != child[j]) {
                    found = false;
                    break;
                }
            }
            if (found)
                return i;
        }
        return -1;
    }

    public static Optional<TorrentMeta> of(String hash, Optional<BencodedDictionary> meta) {
        if (meta.isPresent()) {
            try {
                BencodedDictionary map = meta.get();
                List<MetaFile> list = new ArrayList<>();
                BencodedByteSequence name = (BencodedByteSequence) map.get(BtKeys.NAME);
                BencodedList files = (BencodedList) map.get(BtKeys.FILES);
                if (files != null) {
                    for (BencodedObject e : files) {
                        BencodedDictionary file = (BencodedDictionary) e;
                        BencodedInteger length = (BencodedInteger) file.get(BtKeys.LENGTH);
                        BencodedList path = (BencodedList) file.get(BtKeys.PATH);
                        StringBuilder sb = new StringBuilder();
                        for (BencodedObject p : path) {
                            sb.append("/");
                            BencodedByteSequence pp = (BencodedByteSequence) p;
                            String filePath = pp.toUTF8String();
                            if (".pad".equals(filePath)) {
                                // ignore BEP0049
                                continue;
                            }
                            sb.append(filePath);
                        }
                        list.add(new MetaFile(sb.toString(), length.getValue()));
                    }
                    String utf8String = name.toUTF8String();
                    return Optional.of(new TorrentMeta(hash, utf8String, list));
                } else if (name != null) {
                    BencodedInteger length = (BencodedInteger) map.get(BtKeys.LENGTH);
                    String utf8String = name.toUTF8String();
                    list.add(new MetaFile(utf8String, length.getValue()));
                    return Optional.of(new TorrentMeta(hash, utf8String, list));
                }
            } catch (Exception e) {
                logger.error(e.getMessage(), e);
            }
        }
        return Optional.empty();
    }

    public static Optional<BencodedDictionary> parse(byte[] array) {
        int indexOf = indexOf(array, PIECES, 0);
        if (indexOf < 0)
            return Optional.empty();
        byte[] important = new byte[indexOf + 1];
        // add e to fix up metadata without binary data
        important[indexOf] = 101;
        System.arraycopy(array, 0, important, 0, indexOf);
        return BDecoder.decode(important);
    }
    

    private String name;
    private List<MetaFile> list;
    public long found;
    Genre genre;
    public int count;
    public String hash;
    
    public TorrentMeta() {//
    }


    public TorrentMeta(String hash) {
        this(hash, "NAME", Collections.emptyList());
    }

    public TorrentMeta(String hash, String name) {
        this(hash, name, Collections.emptyList());
    }
    
    public TorrentMeta(String hash, String name, List<MetaFile> list) {
        this.hash = hash;
        this.list = list;
        this.genre = NameFilter.from(name, list);

        this.name = Genre.GAME_REPACK == this.genre ? name.replaceAll(" ", "-") : name;

        this.found = System.currentTimeMillis();
        this.count = list.size();
    }

    
    public String getHash() {
        return hash;
    }
    
    public long getFound() {
        return this.found;
    }

    public Genre getGenre() {
        return this.genre;
    }

    public List<MetaFile> getList() {
        return this.list;
    }

    public String getName() {
        return this.name;
    }
    
    public int getCount() {
        return count;
    }

    @Override
    public String toString() {
        return "TorrentMeta [name=" + this.name + ", list=" + this.list + "]";
    }

    public enum Genre {
        MOVIE_VIDEO("MOV"), TV("TV"), TVEP("TVEP"), MUSIC("MUSIC"), GAME_PC("GAME_PC"), GAME_REPACK("GAME_REPACK"), GAME_PLAYSTATION("GAME_PS"), GAME_NINTENDO("NSW"),
        GAME_XBOX("XBOX"), SOFTWARE("APP"), NA("NA"), XXX("XXX"), ANIME("ANIME"), OS("OS"), EBOOK("EBOOK");

        private String txt;

        private Genre(String txt) {
            this.txt = txt;
        }
        
        public String getTxt() {
            return txt;
        }
    }

    public static final class MetaFile {
        String path;
        long bytes;
        
        public MetaFile() {//
        }

        public MetaFile(String path, long bytes) {
            this.path = path;
            this.bytes = bytes;
        }

        public long getBytes() {
            return this.bytes;
        }

        public String getPath() {
            return this.path;
        }

        @Override
        public String toString() {
            return "MetaFile [path=" + this.path + ", bytes=" + this.bytes + "]";
        }
    }

    public static Entry toEntry(String infoHash, TorrentMeta meta) {
        Genre genre = meta.genre;
        long size = 0L;
        for (MetaFile b : meta.list) {
            size += b.bytes;
        }
        String name = meta.getName();
        if (name.indexOf(',') >= 0) {
            name = name.replace(',', '_');
        }
        if (name.indexOf('\"') >= 0) {
            name = name.replace('\"', '_');
        }
        return new Entry(name, infoHash, meta.count, meta.getFound(), size, genre.getTxt(), 0);
    }
}
