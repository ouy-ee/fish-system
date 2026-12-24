package com.fish.client;

import com.fish.common.model.Fish;
import com.fish.common.protocol.MessageType;
import com.fish.common.protocol.Request;
import com.fish.common.protocol.Response;
import com.fish.common.constant.SystemConstants;

import java.util.HashMap;
import java.util.Map;

public class CommonCheckTest {
    public static void main(String[] args) {
        // 1. 测试 Fish 字段和空值
        Fish fish = new Fish();
        fish.setId("F0001");
        fish.setNameCn("大黄鱼");
        fish.setScientificName("Larimichthys crocea");
        fish.setFamily("石首鱼科");
        fish.setHabitat("东海");
        fish.setMaxLengthCm(null); // 测试空体长
        fish.setSourceRef("data/fish.csv");
        fish.setDescription("测试描述");

        System.out.println("Fish id = " + fish.getId());
        System.out.println("Fish nameCn = " + fish.getNameCn());
        System.out.println("Fish maxLengthCm = " + fish.getMaxLengthCm());

        // 2. 测试 Request
        Request request = new Request();
        request.setType(MessageType.QUERY);
        Map<String, Object> data = new HashMap<>();
        data.put("keyword", "大黄鱼");
        data.put("family", "石首鱼科");
        request.setData(data);

        System.out.println("Request type = " + request.getType());
        System.out.println("Request data = " + request.getData());

        // 3. 测试 Response
        Response<Fish> response = new Response<>();
        response.setCode(SystemConstants.SUCCESS);
        response.setMessage("success");
        response.setData(fish);

        System.out.println("Response code = " + response.getCode());
        System.out.println("Response message = " + response.getMessage());
        System.out.println("Response fish = " + response.getData().getNameCn());

        // 4. 简单检查
        if (!"F0001".equals(fish.getId())) {
            throw new RuntimeException("Fish id 测试失败");
        }
        if (request.getType() != MessageType.QUERY) {
            throw new RuntimeException("MessageType 测试失败");
        }
        if (response.getData() == null) {
            throw new RuntimeException("Response.data 测试失败");
        }

        System.out.println("common 模块检查通过");
    }
}