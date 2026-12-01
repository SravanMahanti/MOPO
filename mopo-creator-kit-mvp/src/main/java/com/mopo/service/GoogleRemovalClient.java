package com.mopo.service;

/**
 * Client for the Google Search Console removals API.
 *
 * <p>No implementation exists in the repo yet: submitting a real removal
 * request needs Search Console API credentials, which have not been
 * configured. When credentials are available, add an implementation of this
 * interface as a bean and {@link GoogleRemovalService} will call it;
 * until then removal requests stay queued as {@code NOT_CONFIGURED} and
 * nothing is submitted.</p>
 *
 * <p>Note: real URL removal goes through the Google Search Console API /
 * Removals tool — not the Safe Browsing API, which the old code comment
 * wrongly named.</p>
 */
public interface GoogleRemovalClient {

    /**
     * Submit a removal request for {@code infringingUrl}.
     *
     * @return the Search Console request id for the submitted removal
     * @throws GoogleRemovalException if the API rejects or fails the request
     */
    String submitRemoval(String infringingUrl) throws GoogleRemovalException;

    /** Thrown when the Search Console API rejects or fails a removal request. */
    class GoogleRemovalException extends RuntimeException {
        public GoogleRemovalException(String message) {
            super(message);
        }

        public GoogleRemovalException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
