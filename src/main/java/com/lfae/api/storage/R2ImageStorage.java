package com.lfae.api.storage;

import com.lfae.api.exceptions.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Keeps image files in a Cloudflare R2 bucket, in production. R2 speaks Amazon S3's protocol, so
 * this uses Amazon's client. Visitors download the files from R2's own address, never through the API.
 */
public class R2ImageStorage implements ImageStorage {
    public static final String UNAVAILABLE = "IMAGE_STORAGE_UNAVAILABLE";

    // A browser may keep a photo for a year, as its file never changes. Cloudflare's copy is checked
    // every day (s-maxage), so a deleted photo stops being served within a day
    private static final String CACHE_CONTROL = "public, max-age=31536000, s-maxage=86400, immutable";

    private static final Logger log = LoggerFactory.getLogger(R2ImageStorage.class);

    private final S3Client client;
    private final String bucket;

    R2ImageStorage(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    /** The endpoint is https://ACCOUNT_ID.eu.r2.cloudflarestorage.com for a bucket kept in the EU. Asks R2 nothing yet. */
    public static R2ImageStorage connect(String endpoint, String bucket, String accessKeyId, String secretAccessKey) {
        S3Client client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                // R2 has no regions, but the client asks for one
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .httpClient(UrlConnectionHttpClient.create())
                // R2 refuses Amazon's chunked uploads, and the checksums that come with them
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false)
                        .build())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                // Retries included, so an editor never waits longer for an answer
                .overrideConfiguration(settings -> settings
                        .apiCallAttemptTimeout(Duration.ofSeconds(10))
                        .apiCallTimeout(Duration.ofSeconds(25)))
                .build();
        return new R2ImageStorage(client, bucket);
    }

    // The upload's transaction rolls back, so no row is left without its file. If R2 did keep the
    // file but its answer was lost, the weekly sweep deletes it
    @Override
    public void save(String key, byte[] content, String contentType) {
        try {
            client.putObject(request -> request
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .cacheControl(CACHE_CONTROL)
                            // Only if the key is free
                            .ifNoneMatch("*"),
                    RequestBody.fromBytes(content));
        } catch (SdkException e) {
            log.error("R2 didn't save the image {}", key, e);
            throw new ServiceUnavailableException("The image couldn't be stored. Try again later", UNAVAILABLE);
        }
    }

    @Override
    public Optional<byte[]> read(String key) {
        try {
            return Optional.of(client.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (SdkException e) {
            log.error("R2 didn't give the image {}", key, e);
            throw new ServiceUnavailableException("The image couldn't be read. Try again later", UNAVAILABLE);
        }
    }

    @Override
    public void delete(String key) {
        client.deleteObject(request -> request.bucket(bucket).key(key));
    }

    // R2 answers 1,000 files at a time; the paginator asks for the next page by itself
    @Override
    public List<StoredFile> list() {
        return client.listObjectsV2Paginator(request -> request.bucket(bucket))
                .contents()
                .stream()
                .map(file -> new StoredFile(file.key(), file.lastModified()))
                .toList();
    }
}
