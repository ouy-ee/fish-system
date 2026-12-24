package com.fish.server;

import com.fish.common.model.Fish;
import com.fish.common.protocol.MessageType;

public class CommonTest {
    public static void main(String[] args) {
        Fish fish = new Fish();
        fish.setId("F0001");
        fish.setNameCn("大黄鱼");

        System.out.println(fish.getId());
        System.out.println(fish.getNameCn());
        System.out.println(MessageType.QUERY);
    }
}