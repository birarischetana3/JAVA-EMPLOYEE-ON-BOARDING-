package com.abinfotech.onboarding.document;

import com.abinfotech.onboarding.common.exception.InvalidFileException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    @TempDir
    Path dir;

    @Test
    void storesUnderRandomNameAndLoadsBack() throws Exception {
        FileStorageService storage = new FileStorageService(dir.toString());
        String name = storage.store(new ByteArrayInputStream("%PDF-1.4".getBytes()), "pdf");
        step("stored as %s", name);
        assertThat(name).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(Files.readString(dir.resolve(name))).isEqualTo("%PDF-1.4");
        assertThat(storage.load(name).exists()).isTrue();
    }

    @Test
    void rejectsTraversalAndForeignNames() {
        FileStorageService storage = new FileStorageService(dir.toString());
        for (String bad : new String[]{"../secret.pdf", "/etc/passwd", "x.exe", "..\\a.pdf", ""}) {
            step("load('%s') must be rejected", bad);
            assertThatThrownBy(() -> storage.load(bad)).isInstanceOf(InvalidFileException.class);
        }
    }

    @Test
    void deleteQuietlyRemovesFile() {
        FileStorageService storage = new FileStorageService(dir.toString());
        String name = storage.store(new ByteArrayInputStream(new byte[]{1}), "png");
        storage.deleteQuietly(name);
        step("after delete exists=%s", Files.exists(dir.resolve(name)));
        assertThat(Files.exists(dir.resolve(name))).isFalse();
    }
}
