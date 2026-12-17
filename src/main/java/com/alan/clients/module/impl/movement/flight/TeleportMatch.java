package com.alan.clients.module.impl.movement.flight;

/** Result of comparing an observed server teleport with PredictionTest's tracker. */
enum TeleportMatch {
    PASS,
    MATCH,
    RESYNC,
    FAILED
}
