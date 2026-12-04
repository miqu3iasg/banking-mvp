package com.miqu3iasg.banking.shared.outbox;

/**
 * Dispatches an outbox event to its destination.
 *
 * <p>Implementations are registered as Spring beans and looked up by {@link #eventType()} when the
 * processor starts. Delivery is at least once: the same event may be dispatched again after a
 * failure, so an implementation that performs a side effect (sending, writing a projection) must be
 * idempotent.
 *
 * <p>Design: ADR-0001 ({@code docs/adr/0001-transactional-outbox.md}).
 */
public interface OutboxEventDispatcher {

    /**
     * Returns the event type this dispatcher handles.
     *
     * <p>The value matches {@code OutboxEvent#getEventType()} and must be unique across beans; two
     * dispatchers declaring the same type make {@link OutboxProcessor} fail at startup.
     *
     * @return the event type string
     */
    String eventType();

    /**
     * Dispatches the given outbox event.
     *
     * <p>Throwing records a failed attempt. The event stays pending until it succeeds or exhausts
     * {@link OutboxEvent#MAX_ATTEMPTS}, so a permanent failure should throw rather than return
     * silently; a retryable failure should let the exception escape unchanged.
     *
     * @param event the outbox event, never {@code null}
     * @throws Exception if delivery fails; the event will be retried
     */
    void dispatch(OutboxEvent event) throws Exception;
}
