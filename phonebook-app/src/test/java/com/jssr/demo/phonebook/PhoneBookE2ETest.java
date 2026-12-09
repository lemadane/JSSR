package com.jssr.demo.phonebook;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PhoneBookE2ETest {
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @Test
    void rendersAnnotatedComponentTreeAndStyles() throws Exception {
        var page = get("/");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.headers().firstValue("Content-Type").orElse("")).contains("text/html");
        assertThat(page.body()).contains("Phone Book", "Alex Morgan", "Sam Rivera", "Add contact")
                .doesNotContain("<ContactList", "<ContactRow", "${", "@if", "@for");
        var css = get("/phonebook.css");
        assertThat(css.statusCode()).isEqualTo(200);
        assertThat(css.headers().firstValue("Content-Type").orElse("")).contains("text/css");
    }

    @Test
    void createsSearchesEditsAndDeletesContactThroughHttp() throws Exception {
        String name = "Contact " + UUID.randomUUID();
        redirect(post("/contacts", fields(name, "+63 917 123 4567", "person@example.com")));
        var search = get("/contacts?q=" + encode(name.toUpperCase()));
        assertThat(search.statusCode()).isEqualTo(200);
        assertThat(search.body()).contains(name).doesNotContain("Alex Morgan");
        String edit = editPath(search.body());
        assertThat(get(edit).body()).contains("Save changes", "value=\"" + name + "\"");
        assertThat(get("/contacts?q=917").body()).contains(name);
        assertThat(get("/contacts?q=PERSON%40EXAMPLE.COM").body()).contains(name);
        redirect(post(edit, fields(name + " Updated", "555-7777", "")));
        assertThat(get("/contacts?q=" + encode(name)).body()).contains(name + " Updated", "555-7777")
                .doesNotContain("person@example.com");
        redirect(post(edit.replace("/edit", "/delete"), ""));
        assertThat(get(edit).statusCode()).isEqualTo(404);
        assertThat(get("/contacts?q=" + encode(name)).body()).doesNotContain("<th scope=\"row\">");
    }

    @Test
    void rejectsInvalidInputAndPreservesExistingContact() throws Exception {
        String name = "Validation " + UUID.randomUUID();
        var invalid = post("/contacts", fields(name, "invalid", ""));
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.body()).contains("Enter a phone number", "value=\"" + name + "\"");
        assertThat(get("/contacts?q=" + encode(name)).body()).doesNotContain("<th scope=\"row\">");
        assertThat(post("/contacts", fields(" ", "123", "")).statusCode()).isEqualTo(400);
        assertThat(post("/contacts", fields(name, "123", "invalid")).statusCode()).isEqualTo(400);
        redirect(post("/contacts", fields(name, "123", "")));
        String edit = editPath(get("/contacts?q=" + encode(name)).body());
        assertThat(post(edit, fields(name, "bad", "")).statusCode()).isEqualTo(400);
        assertThat(get(edit).body()).contains("value=\"123\"");
        redirect(post(edit.replace("/edit", "/delete"), ""));
        assertThat(post(edit, fields(name, "123", "")).statusCode()).isEqualTo(404);
        assertThat(post(edit.replace("/edit", "/delete"), "").statusCode()).isEqualTo(404);
    }

    @Test
    void escapesContactTextAndSearchAttributes() throws Exception {
        String marker = UUID.randomUUID().toString();
        String name = marker + " <Friends> & \"Family\"";
        redirect(post("/contacts", fields(name, "12345", "")));
        var page = get("/contacts?q=" + encode(marker));
        assertThat(page.body()).contains("&lt;Friends&gt;", "&amp;", "&quot;Family&quot;").doesNotContain("<Friends>");
        var query = get("/contacts?q=" + encode("\"<Friends>&"));
        assertThat(query.statusCode()).isEqualTo(200);
        assertThat(query.body()).contains("value=\"&quot;&lt;Friends&gt;&amp;\"");
        redirect(post(editPath(page.body()).replace("/edit", "/delete"), ""));
    }

    private String editPath(String html) {
        var matcher = Pattern.compile("href=\"(/contacts/\\d+/edit)\"").matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
    private void redirect(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(303);
        assertThat(response.headers().firstValue("Location")).contains("/contacts");
    }
    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private HttpResponse<String> post(String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    private String fields(String name, String phone, String email) {
        return "name=" + encode(name) + "&phone=" + encode(phone) + "&email=" + encode(email);
    }
    private String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
