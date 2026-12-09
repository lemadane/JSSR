package com.jssr.test.app;

import com.jssr.annotation.JssrComponent;

@JssrComponent
public record UserCard(String name, boolean active) {
    public String render() {
        return "<h1>${name}</h1>@if(active) { <span>Active</span> }";
    }
}
