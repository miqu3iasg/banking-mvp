package com.miqu3iasg.banking.shared.outbox;

/**
 * Dispatches an outbox event to its destination.
 *
 * <p>Implementations are registered as Spring beans and looked up by event type at processing time.
 */
public interface OutboxEventDispatcher {

    /**
     * Returns the event type this dispatcher handles.
     *
     * @return the event type string
     */
    String eventType();

    /**
     * Dispatches the given outbox event.
     *
     * @param event the outbox event, never {@code null}
     * @throws Exception if delivery fails; the event will be retried
     */
    void dispatch(OutboxEvent event) throws Exception;
}
