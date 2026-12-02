package com.naelir.dht;

import java.io.IOException;
import java.nio.ByteBuffer;

import com.github.cdefgah.bencoder4j.CircularReferenceException;
import com.github.cdefgah.bencoder4j.model.BencodedDictionary;

public class NotImplementedRequest implements IRequest {

    private String method;

    public NotImplementedRequest(String method) {
        this.method = method;
    }

    @Override
    public void decode(BencodedDictionary map) throws IOException, CircularReferenceException {
        // TODO Auto-generated method stub

    }

    @Override
    public byte[] encode() {
        // TODO Auto-generated method stub
        return null;
    }

    @Override
    public ByteBuffer id() {
        // TODO Auto-generated method stub
        return null;
    }

    @Override
    public String method() {
        // TODO Auto-generated method stub
        return null;
    }

    @Override
    public ByteBuffer tid() {
        // TODO Auto-generated method stub
        return null;
    }

}
