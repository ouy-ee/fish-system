package com.fish.client.model;

import com.fish.common.model.Fish;

/**
 * GET_DETAIL 详情结果：鱼类八字段与服务器返回的受控图片相对路径。
 *
 * <p>imagePath 由服务器根据 fishId 生成（例如 images/F0001.jpg），
 * 图片不存在时为 null，客户端不得自行拼接任意绝对路径。</p>
 */
public record FishDetail(Fish fish, String imagePath) {
    public FishDetail {
        if (fish == null) {
            throw new IllegalArgumentException("鱼类资料不能为空");
        }
        imagePath = imagePath == null || imagePath.isBlank() ? null : imagePath.trim();
    }

    /** 服务器是否返回了可用图片路径。 */
    public boolean hasImage() {
        return imagePath != null;
    }
}
