package com.example.cjoagent.layer.application.support;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.example.cjoagent.layer.domain.model.TrackingLink;
import com.example.cjoagent.layer.domain.model.TrackingLink.Kind;

/** Gắn ảnh theo dõi mở thư và link của nút được đánh dấu vào HTML Email. */
@Component
public class EmailTracking {
    static final String MARKER = "data-cjo-track";
    private static final String FIELD = "body";
    private static final int MAX_URL = 2048;
    private static final Pattern FULL_DOCUMENT =
            Pattern.compile("<(?:!doctype|html|head|body)\\b", Pattern.CASE_INSENSITIVE);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String baseUrl;

    public EmailTracking(@Value("${cjo.public.base-url:}") String baseUrl) {
        var value = baseUrl.strip().replaceAll("/+$", "");
        if (!value.isEmpty()) {
            try {
                httpUrl(value);
            } catch (Invalid ex) {
                throw new IllegalStateException(
                        "cjo.public.base-url cần là URL http hoặc https.", ex);
            }
        }
        this.baseUrl = value;
    }

    public record Tracked(String html, List<TrackingLink> links) {}

    /** Chưa có URL công khai thì email được gửi nguyên bản. */
    public boolean enabled() {
        return !baseUrl.isEmpty();
    }

    public static boolean hasButton(String html) {
        return button(parse(html)) != null;
    }

    /** Kiểm tra mẫu khi lưu. Trang đích có biến được kiểm tra lại sau khi điền hồ sơ. */
    public static void validateTemplate(String html) {
        var button = button(parse(html));
        if (button != null && !button.attr("href").contains("{{")) {
            target(button);
        }
    }

    /** Thay link của nút, chèn ảnh vào cuối thư và trả các token cần lưu cùng lần gửi. */
    public Tracked apply(String html) {
        var document = parse(html);
        var links = new ArrayList<TrackingLink>();
        var button = button(document);
        if (button != null) {
            var link = new TrackingLink(Kind.CLICK, token(), target(button));
            button.attr("href", baseUrl + "/t/" + link.token()).removeAttr(MARKER);
            links.add(link);
        }
        var view = new TrackingLink(Kind.VIEW, token(), null);
        document.body()
                .appendElement("img")
                .attr("src", baseUrl + "/o/" + view.token())
                .attr("width", "1")
                .attr("height", "1")
                .attr("alt", "");
        links.add(view);
        var full = FULL_DOCUMENT.matcher(html).find();
        return new Tracked(
                full ? document.outerHtml() : document.body().html(), List.copyOf(links));
    }

    private static Document parse(String html) {
        var document =
                FULL_DOCUMENT.matcher(html).find()
                        ? Jsoup.parse(html)
                        : Jsoup.parseBodyFragment(html);
        document.outputSettings().prettyPrint(false);
        return document;
    }

    private static Element button(Document document) {
        var marked = document.getElementsByAttribute(MARKER);
        if (marked.size() > 1) {
            throw new Invalid(FIELD, "Mỗi email chỉ có tối đa một nút theo dõi.");
        }
        var button = marked.first();
        if (button != null && !"a".equals(button.normalName())) {
            throw new Invalid(FIELD, "Nút theo dõi phải là thẻ <a>.");
        }
        return button;
    }

    private static String target(Element button) {
        var href = button.attr("href").strip();
        return href.isEmpty() ? null : httpUrl(href);
    }

    private static String httpUrl(String value) {
        try {
            var uri = new URI(value);
            var scheme = uri.getScheme();
            var url = uri.toASCIIString();
            if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null
                    && url.length() <= MAX_URL) {
                return url;
            }
        } catch (URISyntaxException ignored) {
            // Trả cùng một lỗi nhập liệu cho mọi URL không dùng được.
        }
        throw new Invalid(FIELD, "Trang đích của nút theo dõi cần là URL http hoặc https.");
    }

    private static String token() {
        var bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
