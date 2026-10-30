package com.example.bodysense;

/**
 * Supplies the current truth about the body. Implement this by reading your injury system
 * (on the client, from synced data). The screen calls it a couple of times per second while open,
 * so symptoms can change while the player is looking.
 */
public interface BodySource {
    BodyTruth snapshot();
}
