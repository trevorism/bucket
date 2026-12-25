package com.trevorism.service

import com.google.api.gax.paging.Page
import com.google.cloud.NoCredentials
import com.google.cloud.storage.Blob
import com.google.cloud.storage.BlobId
import com.google.cloud.storage.BlobInfo
import com.google.cloud.storage.BucketInfo
import com.google.cloud.storage.Storage
import com.google.cloud.storage.StorageException
import com.google.cloud.storage.StorageOptions
import com.trevorism.bean.StorageProvider
import io.micronaut.core.io.buffer.ReadBufferFactory
import io.micronaut.http.HttpRequest
import io.micronaut.http.MediaType
import io.micronaut.http.multipart.CompletedFileUpload
import io.micronaut.http.multipart.FormFieldMetadata
import io.micronaut.security.authentication.ServerAuthentication
import org.junit.jupiter.api.Test

import static org.junit.jupiter.api.Assertions.assertThrows

class CloudStorageRepositoryTest {

    private static final String SHARED_BUCKET = "trevorism"
    private static final String TENANT = "1234"
    private static final String TENANT_BUCKET = "trevorism-1234"
    private static final long ABSENT_GENERATION = 0L

    @Test
    void testListAllFilesReturnsEveryStoredObject() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["root.txt": "a", "docs/nested.txt": "b"])

        assert ["docs/nested.txt", "root.txt"] == repositoryFor(fake).listAllFiles().sort()
    }

    @Test
    void testListAllFilesOmitsDirectoryPlaceholders() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["docs/": "", "docs/nested.txt": "b"])

        assert ["docs/nested.txt"] == repositoryFor(fake).listAllFiles()
    }

    @Test
    void testListAllFilesIsEmptyForAnEmptyBucket() {
        assert [] == repositoryFor(bucketContaining(SHARED_BUCKET)).listAllFiles()
    }

    @Test
    void testListAllFilesReadsTheTenantBucketRatherThanTheSharedOne() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["shared.txt": "shared"])
        fake.givenBucket(TENANT_BUCKET, ["tenant.txt": "tenant"])

        assert ["tenant.txt"] == repositoryFor(fake, TENANT).listAllFiles()
        assert [TENANT_BUCKET] == fake.listedBuckets
    }

    @Test
    void testTenantBucketNeverCollidesWithTheBucketService() {
        ["1234", "acme", "trevorism"].each { String tenant ->
            FakeStorage fake = bucketContaining(SHARED_BUCKET, ["shared.txt": "shared"])
            fake.givenBucket("${SHARED_BUCKET}-${tenant}", ["tenant.txt": "tenant"])

            assert ["tenant.txt"] == repositoryFor(fake, tenant).listAllFiles()
            assert !(SHARED_BUCKET in fake.listedBuckets)
            assert !(SHARED_BUCKET in fake.bucketLookups)
        }
    }

    @Test
    void testReadReturnsTheStoredContent() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["docs/nested.txt": "payload"])

        assert "payload" == new String(repositoryFor(fake).read("docs/nested.txt"), "UTF-8")
    }

    @Test
    void testReadReturnsNullWhenTheObjectIsMissing() {
        assert null == repositoryFor(bucketContaining(SHARED_BUCKET)).read("absent.txt")
    }

    @Test
    void testReadServesTheTenantCopyOfASharedPath() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["report.txt": "shared"])
        fake.givenBucket(TENANT_BUCKET, ["report.txt": "tenant"])

        assert "tenant" == new String(repositoryFor(fake, TENANT).read("report.txt"), "UTF-8")
    }

    @Test
    void testDeleteRemovesTheObjectAndReturnsThePath() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["doomed.txt": "a", "kept.txt": "b"])

        assert "doomed.txt" == repositoryFor(fake).delete("doomed.txt")
        assert ["kept.txt"] == fake.namesIn(SHARED_BUCKET)
    }

    @Test
    void testDeleteReturnsNullWhenTheObjectIsMissing() {
        assert null == repositoryFor(bucketContaining(SHARED_BUCKET)).delete("absent.txt")
    }

    @Test
    void testDeleteLeavesTheSharedCopyOfATenantPathAlone() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["report.txt": "shared"])
        fake.givenBucket(TENANT_BUCKET, ["report.txt": "tenant"])

        assert "report.txt" == repositoryFor(fake, TENANT).delete("report.txt")
        assert ["report.txt"] == fake.namesIn(SHARED_BUCKET)
        assert [] == fake.namesIn(TENANT_BUCKET)
    }

    @Test
    void testCreatingANewObjectRequiresThatItStillDoesNotExist() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET)

        assert "new.txt" == repositoryFor(fake).create("new.txt", upload("fresh"))

        assert [Storage.BlobWriteOption.doesNotExist()] == fake.recordedWriteOptions
        assert "fresh" == fake.contentAt(SHARED_BUCKET, "new.txt")
    }

    @Test
    void testOverwritingAnExistingObjectRequiresItsCurrentGeneration() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["existing.txt": "old"])
        long liveGeneration = fake.generationAt(SHARED_BUCKET, "existing.txt")

        assert "existing.txt" == repositoryFor(fake).create("existing.txt", upload("new"))

        assert [Storage.BlobWriteOption.generationMatch(liveGeneration)] == fake.recordedWriteOptions
        assert "new" == fake.contentAt(SHARED_BUCKET, "existing.txt")
    }

    @Test
    void testOverwriteIsRejectedWhenAnotherWriteLandsFirst() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["contended.txt": "old"])
        fake.concurrentWritesBeforeUpload = 1

        StorageException rejected = assertThrows(StorageException) {
            repositoryFor(fake).create("contended.txt", upload("mine"))
        }

        assert 412 == rejected.code
        assert "concurrent" == fake.contentAt(SHARED_BUCKET, "contended.txt")
    }

    @Test
    void testCreateIsRejectedWhenTheObjectAppearsFirst() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET)
        fake.concurrentWritesBeforeUpload = 1

        assert 412 == assertThrows(StorageException) {
            repositoryFor(fake).create("raced.txt", upload("mine"))
        }.code
        assert "concurrent" == fake.contentAt(SHARED_BUCKET, "raced.txt")
    }

    @Test
    void testCreateWritesIntoTheTenantBucket() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET)
        fake.givenBucket(TENANT_BUCKET)

        repositoryFor(fake, TENANT).create("new.txt", upload("tenant"))

        assert [] == fake.namesIn(SHARED_BUCKET)
        assert ["new.txt"] == fake.namesIn(TENANT_BUCKET)
    }

    @Test
    void testListAllFilesIsEmptyWhenTheBucketHasNeverBeenCreated() {
        assert [] == repositoryFor(new FakeStorage()).listAllFiles()
    }

    @Test
    void testReadIsNotFoundWhenTheBucketHasNeverBeenCreated() {
        assert null == repositoryFor(new FakeStorage()).read("missing.txt")
    }

    @Test
    void testDeleteIsNotFoundWhenTheBucketHasNeverBeenCreated() {
        assert null == repositoryFor(new FakeStorage()).delete("missing.txt")
    }

    @Test
    void testATenantThatHasNeverUploadedGetsAnEmptyListRatherThanAnError() {
        FakeStorage fake = bucketContaining(SHARED_BUCKET, ["shared.txt": "a"])

        assert [] == repositoryFor(fake, TENANT).listAllFiles()
    }

    private static DataRepository repositoryFor(FakeStorage fake, String tenant = null) {
        return new CloudStorageRepository(providerFor(fake, tenant))
    }

    private static StorageProvider providerFor(FakeStorage fake, String tenant) {
        Storage fakeStorage = fake.storage
        StorageProvider provider = new StorageProvider() {
            @Override
            Storage getStorage() {
                return fakeStorage
            }
        }
        if (tenant) {
            provider.setRequest([getAttribute: { String name, Class<ServerAuthentication> type ->
                Optional.of(new ServerAuthentication("user", [], [tenant: tenant]))
            }] as HttpRequest)
        }
        return provider
    }

    private static FakeStorage bucketContaining(String bucketName, Map<String, String> contents = [:]) {
        FakeStorage fake = new FakeStorage()
        fake.givenBucket(bucketName, contents)
        return fake
    }

    private static CompletedFileUpload upload(String content) {
        FormFieldMetadata metadata = new FormFieldMetadata("file", "upload.txt", MediaType.TEXT_PLAIN_TYPE)
        return CompletedFileUpload.ofMemory(metadata, ReadBufferFactory.getJdkFactory().adapt(content.getBytes("UTF-8")))
    }

    private static class StoredBlob {
        byte[] content
        long generation
    }

    private static class FakeStorage {
        Map<String, Map<String, StoredBlob>> buckets = [:]
        List<Storage.BlobWriteOption> recordedWriteOptions = []
        List<String> listedBuckets = []
        List<String> bucketLookups = []
        int concurrentWritesBeforeUpload
        private long nextGeneration = 1L

        Storage storage = [
                getOptions  : { -> StorageOptions.newBuilder().setProjectId("test").setCredentials(NoCredentials.getInstance()).build() },
                get         : { Object[] args -> resolveGet(args) },
                list        : { Object[] args -> listBlobs(args[0] as String) },
                readAllBytes: { Object[] args -> storedAt(args[0] as BlobId)?.content },
                delete      : { Object[] args -> removeBlob(args[0] as BlobId) },
                createFrom  : { Object[] args ->
                    writeBlob(args[0] as BlobInfo, args[1] as InputStream, args.last() as Storage.BlobWriteOption[])
                }
        ] as Storage

        void givenBucket(String bucketName, Map<String, String> contents = [:]) {
            buckets.put(bucketName, [:])
            contents.each { String name, String content -> store(bucketName, name, content.getBytes("UTF-8")) }
        }

        List<String> namesIn(String bucketName) {
            return new ArrayList<String>(buckets.get(bucketName).keySet())
        }

        String contentAt(String bucketName, String name) {
            return new String(buckets.get(bucketName).get(name).content, "UTF-8")
        }

        long generationAt(String bucketName, String name) {
            return buckets.get(bucketName).get(name).generation
        }

        private Object resolveGet(Object[] args) {
            if (args[0] instanceof BlobId) {
                return blobAt((BlobId) args[0])
            }
            if (args.length > 1 && args[1] instanceof String) {
                return blobAt(BlobId.of((String) args[0], (String) args[1]))
            }
            return bucketAt((String) args[0])
        }

        private Object bucketAt(String bucketName) {
            bucketLookups << bucketName
            if (!buckets.containsKey(bucketName)) {
                return null
            }
            return BucketInfo.newBuilder(bucketName).build().asBucket(storage)
        }

        private Blob blobAt(BlobId blobId) {
            StoredBlob stored = storedAt(blobId)
            if (!stored) {
                return null
            }
            return BlobInfo.newBuilder(BlobId.of(blobId.bucket, blobId.name, stored.generation)).build().asBlob(storage)
        }

        private StoredBlob storedAt(BlobId blobId) {
            return buckets.get(blobId.bucket)?.get(blobId.name)
        }

        private Page<Blob> listBlobs(String bucketName) {
            listedBuckets << bucketName
            List<Blob> blobs = namesIn(bucketName).collect { blobAt(BlobId.of(bucketName, it)) }
            return [iterateAll: { -> blobs }] as Page
        }

        private boolean removeBlob(BlobId blobId) {
            return buckets.get(blobId.bucket)?.remove(blobId.name) != null
        }

        private Blob writeBlob(BlobInfo blobInfo, InputStream content, Storage.BlobWriteOption[] options) {
            recordedWriteOptions.addAll(options)
            BlobId blobId = blobInfo.blobId
            Map<String, StoredBlob> bucket = buckets.get(blobId.bucket)
            if (bucket == null) {
                throw new StorageException(404, "bucket ${blobId.bucket} does not exist")
            }
            landConcurrentWrites(blobId)
            enforcePreconditions(bucket.get(blobId.name), options)
            store(blobId.bucket, blobId.name, content.bytes)
            return blobAt(blobId)
        }

        private void landConcurrentWrites(BlobId blobId) {
            while (concurrentWritesBeforeUpload > 0) {
                concurrentWritesBeforeUpload--
                store(blobId.bucket, blobId.name, "concurrent".getBytes("UTF-8"))
            }
        }

        private void enforcePreconditions(StoredBlob live, Storage.BlobWriteOption[] options) {
            Long required = requiredGeneration(options)
            if (required == null) {
                return
            }
            long liveGeneration = live == null ? ABSENT_GENERATION : live.generation
            if (liveGeneration != required) {
                throw new StorageException(412, "Precondition Failed")
            }
        }

        private Long requiredGeneration(Storage.BlobWriteOption[] options) {
            return (ABSENT_GENERATION..nextGeneration).find { Storage.BlobWriteOption.generationMatch(it) in options }
        }

        private void store(String bucketName, String name, byte[] content) {
            buckets.get(bucketName).put(name, new StoredBlob(content: content, generation: nextGeneration++))
        }
    }
}
