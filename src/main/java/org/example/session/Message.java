package org.example.session;

import java.util.Objects;

/** 一条对话消息：角色 + 内容。 */
public class Message {

    public enum Role {
        USER, ASSISTANT
    }

    private final Role role;
    private final String content;

    public Message(Role role, String content) {
        this.role = Objects.requireNonNull(role, "role 不能为空");
        this.content = content == null ? "" : content;
    }

    public Role role() {
        return role;
    }

    public String content() {
        return content;
    }
}
