package com.mopo.service;

import java.nio.file.Path;

/**
 * Where rendered supercut videos (and yt-dlp staging downloads) live.
 *
 * <p>Today this is local disk ({@link LocalDiskSupercutStorage} under the
 * JVM temp dir: {@code mopo-supercuts/} for FFmpeg output,
 * {@code mopo-downloads/} for yt-dlp staging). That is fine for a
 * single-instance dev deploy and is <b>not</b> production storage: local
 * disk is lost on redeploy, is not shared across instances, and grows
 * without bound (nothing here deletes old renders).</p>
 *
 * <p>To move off local disk, implement this port against object storage
 * (S3 or R2) and register that bean as {@code @Primary}. The choice of
 * provider — and any bucket — is deliberately <b>not</b> made here: no
 * bucket or account is created by this work, and the provider decision
 * (S3 vs R2, lifecycle/retention rules, CDN for playback) is open for
 * Sravan. The port is the seam; the local implementation is the default
 * until that decision lands.</p>
 */
public interface SupercutStoragePort {

    /** Directory rendered supercut MP4s are written to. */
    Path renderedVideoDirectory();

    /** Directory yt-dlp staging downloads are written to. */
    Path downloadDirectory();

    /** Full path for a rendered video file name. */
    default Path renderedVideoPath(String fileName) {
        return renderedVideoDirectory().resolve(fileName);
    }

    /** Full path for a staged download file name. */
    default Path downloadPath(String fileName) {
        return downloadDirectory().resolve(fileName);
    }
}
