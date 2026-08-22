package com.morarix.example;

/** The widgets DTO — serialized/deserialized as {"id": <int>, "name": "<string>"}. */
public record Widget(int id, String name) {
}
