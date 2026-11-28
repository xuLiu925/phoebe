package com.rebuild.phoebe.domain.api.baobaozhidao;

import lombok.Data;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 宝宝知道请求：act = add / update / delete；表单编码提交。
 */
@Data
public class BaobaoRequest {
    public static final String ADD = "add";
    public static final String UPDATE = "update";
    public static final String DEL = "delete";

    private String act;
    private String title;
    private String content;
    private Long qid;
    private Integer cm;
    private String name;
    private String uid;

    public static BaobaoRequest of(String act, BaobaoProperties props) {
        BaobaoRequest r = new BaobaoRequest();
        r.setAct(act);
        r.setCm(props.getCm());
        r.setName(props.getName());
        r.setUid(props.getUid());
        return r;
    }

    public void setTitle(String title) {
        this.title = title == null ? null : title.replace("\u00a0", " ").trim();
    }

    public void setContent(String content) {
        this.content = content == null ? null : content.replace("\u00a0", " ").trim();
    }

    public String getRequestBody() {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("act", act);
        form.put("title", title);
        form.put("content", content);
        form.put("qid", qid);
        form.put("cm", cm);
        form.put("name", name);
        form.put("uid", uid);
        return form.entrySet().stream()
                .filter(e -> e.getValue() != null)
                .map(e -> e.getKey() + "=" + URLEncoder.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
