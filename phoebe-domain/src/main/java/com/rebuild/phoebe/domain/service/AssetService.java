package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.entity.EnterpriseKnowledge;
import com.rebuild.phoebe.domain.entity.ImageAsset;
import com.rebuild.phoebe.domain.repository.EnterpriseKnowledgeRepository;
import com.rebuild.phoebe.domain.repository.ImageAssetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/** 资源管理 [P:A]：企业知识管理、图片管理。 */
@Service
@RequiredArgsConstructor
public class AssetService {
    /** 4 种裁剪尺寸 [P:A 存在]，具体比例 [U]。 */
    public static final Set<String> CROP_RATIOS = Set.of("1:1", "4:3", "16:9", "3:1");

    private final EnterpriseKnowledgeRepository knowledgeRepository;
    private final ImageAssetRepository imageRepository;
    private final Guard guard;
    private final OpLogService opLog;

    public List<EnterpriseKnowledge> knowledge() {
        return knowledgeRepository.findByAccountIdOrderByIdDesc(UserContext.requireAccountId());
    }

    public EnterpriseKnowledge saveKnowledge(Long id, String title, String content) {
        if (title == null || title.isBlank() || content == null || content.isBlank()) {
            throw BizException.badRequest("标题和内容不能为空");
        }
        EnterpriseKnowledge k;
        if (id == null) {
            k = new EnterpriseKnowledge();
            k.setAccountId(UserContext.requireAccountId());
        } else {
            k = guard.knowledge(id);
        }
        k.setTitle(title.trim());
        k.setContent(content.trim());
        k = knowledgeRepository.save(k);
        opLog.log(k.getAccountId(), "KNOWLEDGE", k.getId(), id == null ? "CREATE" : "UPDATE", title);
        return k;
    }

    public void deleteKnowledge(Long id) {
        EnterpriseKnowledge k = guard.knowledge(id);
        knowledgeRepository.delete(k);
        opLog.log(k.getAccountId(), "KNOWLEDGE", id, "DELETE", k.getTitle());
    }

    public List<ImageAsset> images() {
        return imageRepository.findByAccountIdOrderByIdDesc(UserContext.requireAccountId());
    }

    public ImageAsset addImage(String name, String url, Integer width, Integer height, String source, String cropRatio) {
        if (cropRatio != null && !cropRatio.isBlank() && !CROP_RATIOS.contains(cropRatio)) {
            throw BizException.badRequest("裁剪尺寸仅支持 " + CROP_RATIOS);
        }
        ImageAsset img = new ImageAsset();
        img.setAccountId(UserContext.requireAccountId());
        img.setName(name);
        img.setUrl(url);
        img.setWidth(width);
        img.setHeight(height);
        img.setSource(source == null ? "UPLOAD" : source);
        img.setCropRatio(cropRatio);
        img = imageRepository.save(img);
        opLog.log(img.getAccountId(), "IMAGE", img.getId(), "CREATE", name);
        return img;
    }

    public void deleteImage(Long id) {
        ImageAsset img = guard.image(id);
        imageRepository.delete(img);
        opLog.log(img.getAccountId(), "IMAGE", id, "DELETE", img.getName());
    }
}
