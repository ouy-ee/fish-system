package com.fish.common.protocol;

import java.util.Map;

public class Request {
    private MessageType type;
    private Map<String, Object> data;

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
    }
}