package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.entity.TakedownDeliveryAttempt;
import com.mopo.repository.DmcaTakedownRepository;
import com.mopo.repository.TakedownDeliveryAttemptRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Takedown delivery status transitions. No real email is sent and no real
 * Google request is made — the mail sender and the Search Console client
 * are stubs, and HTTP re-checks use a mocked RestTemplate.
 */
@ExtendWith(MockitoExtension.class)
class TakedownDeliveryTest {

    @Mock
    private DmcaTakedownRepository takedownRepository;

    @Mock
    private TakedownDeliveryAttemptRepository attemptRepository;

    @Mock
    private RestTemplate restTemplate;

    private ArgumentCaptor<TakedownDeliveryAttempt> attemptCaptor;

    @BeforeEach
    void setUp() {
        attemptCaptor = ArgumentCaptor.forClass(TakedownDeliveryAttempt.class);
        when(takedownRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    /** Submission tests persist a receipt per attempt; recheck tests never touch this repo. */
    private void stubAttemptSave() {
        when(attemptRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private DmcaTakedownNotice notice() {
        DmcaTakedownNotice notice = new DmcaTakedownNotice(1L, 10L, "https://example.com/pirated.mp4");
        notice.setId(1L);
        notice.setMovieTitle("Test Movie");
        notice.setHostingProvider("ExampleHost");
        notice.setHostingProviderEmail("abuse@example.com");
        notice.setNoticeText("DMCA takedown notice text");
        notice.setStatus("DRAFT");
        return notice;
    }

    private DmcaTakedownNotice sentNotice() {
        DmcaTakedownNotice notice = notice();
        notice.setStatus("SENT");
        notice.setSentAt(LocalDateTime.now().minusDays(8));
        return notice;
    }

    private TakedownSubmissionService serviceWith(TakedownDeliveryPort port) {
        return serviceWith(port, new GoogleRemovalService(Optional.empty()));
    }

    private TakedownSubmissionService serviceWith(TakedownDeliveryPort port, GoogleRemovalService google) {
        return new TakedownSubmissionService(takedownRepository, attemptRepository, port, google);
    }

    private void stubNotice(DmcaTakedownNotice notice) {
        when(takedownRepository.findById(1L)).thenReturn(Optional.of(notice));
    }

    @Test
    void loggingDeliveryIsNotConfiguredNeverSent() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        stubNotice(notice);

        serviceWith(new LoggingTakedownDelivery()).submitDmcaNotice(1L);

        assertEquals("NOT_CONFIGURED", notice.getStatus(), "Logging alone must never mark a notice SENT");
        assertNull(notice.getSentAt());
        assertEquals(0, notice.getRetryCount(), "A logging-only outcome is not a real attempt");
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("EMAIL", attemptCaptor.getValue().getChannel());
        assertEquals("NOT_CONFIGURED", attemptCaptor.getValue().getStatus());
        assertTrue(attemptCaptor.getValue().getProviderResponse().contains("No mail provider"));
    }

    @Test
    void noHostingProviderEmailIsNotConfiguredWithoutCallingPort() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        notice.setHostingProviderEmail(null);
        stubNotice(notice);
        TakedownDeliveryPort port = mock(TakedownDeliveryPort.class);

        serviceWith(port).submitDmcaNotice(1L);

        assertEquals("NOT_CONFIGURED", notice.getStatus());
        verifyNoInteractions(port);
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("NOT_CONFIGURED", attemptCaptor.getValue().getStatus());
    }

    @Test
    void stubbedMailSenderAcceptingMarksSent() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        stubNotice(notice);
        TakedownMailSender mailSender = mock(TakedownMailSender.class);
        when(mailSender.send(anyString(), anyString(), anyString())).thenReturn("msg-123");

        serviceWith(new EmailTakedownDelivery(mailSender)).submitDmcaNotice(1L);

        assertEquals("SENT", notice.getStatus());
        assertNotNull(notice.getSentAt(), "sentAt is set only when the provider accepts the notice");
        assertEquals(1, notice.getRetryCount(), "An accepted send is a real attempt");
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("SENT", attemptCaptor.getValue().getStatus());
        assertTrue(attemptCaptor.getValue().getProviderResponse().contains("msg-123"));
    }

    @Test
    void mailSenderThrowingMarksFailedWithResponseRecorded() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        stubNotice(notice);
        TakedownMailSender mailSender = mock(TakedownMailSender.class);
        when(mailSender.send(anyString(), anyString(), anyString()))
                .thenThrow(new TakedownMailSender.MailDeliveryException("SMTP 550 rejected"));

        serviceWith(new EmailTakedownDelivery(mailSender)).submitDmcaNotice(1L);

        assertEquals("FAILED", notice.getStatus());
        assertNull(notice.getSentAt(), "A rejected send is not SENT");
        assertEquals(1, notice.getRetryCount(), "A rejected send is still a real attempt");
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("FAILED", attemptCaptor.getValue().getStatus());
        assertTrue(attemptCaptor.getValue().getProviderResponse().contains("550"));
    }

    @Test
    void googleRemovalWithoutCredentialsIsNotConfigured() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        stubNotice(notice);

        serviceWith(new LoggingTakedownDelivery()).submitGoogleRemoval(1L);

        assertEquals("NOT_CONFIGURED", notice.getStatus(), "No credentials must never fake a SENT removal");
        assertNull(notice.getGoogleRequestId());
        assertNull(notice.getSentAt());
        assertEquals(0, notice.getRetryCount());
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("GOOGLE_REMOVAL", attemptCaptor.getValue().getChannel());
        assertEquals("NOT_CONFIGURED", attemptCaptor.getValue().getStatus());
        assertTrue(attemptCaptor.getValue().getProviderResponse().contains("credentials not configured"));
    }

    @Test
    void googleRemovalWithStubClientMarksSentAndStoresRequestId() {
        stubAttemptSave();
        DmcaTakedownNotice notice = notice();
        stubNotice(notice);
        GoogleRemovalClient client = url -> "req-abc";
        GoogleRemovalService google = new GoogleRemovalService(Optional.of(client));

        serviceWith(new LoggingTakedownDelivery(), google).submitGoogleRemoval(1L);

        assertEquals("SENT", notice.getStatus());
        assertEquals("req-abc", notice.getGoogleRequestId());
        assertNotNull(notice.getSentAt());
        verify(attemptRepository).save(attemptCaptor.capture());
        assertEquals("GOOGLE_REMOVAL", attemptCaptor.getValue().getChannel());
        assertEquals("SENT", attemptCaptor.getValue().getStatus());
    }

    @Test
    void recheck404MarksRemoved() {
        DmcaTakedownNotice notice = sentNotice();
        stubNotice(notice);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND));
        TakedownRecheckService recheck = new TakedownRecheckService(takedownRepository, restTemplate);

        Optional<DmcaTakedownNotice> result = recheck.recheckNotice(1L);

        assertTrue(result.isPresent());
        assertEquals("REMOVED", result.get().getStatus());
        assertNotNull(result.get().getRemovedAt());
        assertEquals(404, result.get().getLastRecheckStatusCode());
        assertNotNull(result.get().getLastRecheckedAt());
    }

    @Test
    void recheck200LeavesStatusUnchangedWithCodeRecorded() {
        DmcaTakedownNotice notice = sentNotice();
        stubNotice(notice);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenReturn(new ResponseEntity<>(HttpStatus.OK));
        TakedownRecheckService recheck = new TakedownRecheckService(takedownRepository, restTemplate);

        Optional<DmcaTakedownNotice> result = recheck.recheckNotice(1L);

        assertTrue(result.isPresent());
        assertEquals("SENT", result.get().getStatus(), "A live URL must not change the notice status");
        assertNull(result.get().getRemovedAt());
        assertEquals(200, result.get().getLastRecheckStatusCode());
        assertNotNull(result.get().getLastRecheckedAt());
    }

    @Test
    void recheckFallsBackToGetWhenHeadIsRejected() {
        DmcaTakedownNotice notice = sentNotice();
        stubNotice(notice);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.HEAD), isNull(), eq(Void.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.METHOD_NOT_ALLOWED));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), isNull(), eq(Void.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.GONE));
        TakedownRecheckService recheck = new TakedownRecheckService(takedownRepository, restTemplate);

        Optional<DmcaTakedownNotice> result = recheck.recheckNotice(1L);

        assertTrue(result.isPresent());
        assertEquals("REMOVED", result.get().getStatus(), "410 on the GET fallback also means removed");
        assertEquals(410, result.get().getLastRecheckStatusCode());
    }
}
