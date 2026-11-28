package com.rebuild.phoebe.web.config;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateExceptionHandler;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * FreeMarker 模板渲染（邮件正文）。模板放在 classpath 下的 dir 目录。
 */
public final class PhoebeFreeMarkerUtils {
    private static final Configuration CFG = new Configuration(Configuration.VERSION_2_3_32);

    static {
        CFG.setDefaultEncoding(StandardCharsets.UTF_8.name());
        CFG.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        CFG.setClassForTemplateLoading(PhoebeFreeMarkerUtils.class, "/");
    }

    private PhoebeFreeMarkerUtils() {
    }

    public static String parseByClass(String dir, String templateName, Map<String, Object> data) {
        try {
            Template template = CFG.getTemplate(dir + "/" + templateName);
            StringWriter out = new StringWriter();
            template.process(data, out);
            return out.toString();
        } catch (Exception e) {
            throw new IllegalStateException("render template failed: " + templateName, e);
        }
    }
}
