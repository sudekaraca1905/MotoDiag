package com.motodiag.ai.ui;

/** Sohbet listesindeki tek bir balon. */
final class ChatMessage {

    enum Type { USER, BOT, TYPING, ERROR }

    final Type type;
    final String text;

    ChatMessage(Type type, String text) {
        this.type = type;
        this.text = text;
    }
}
