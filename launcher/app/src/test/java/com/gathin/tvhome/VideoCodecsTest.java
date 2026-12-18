package com.gathin.tvhome;

import java.io.File;
import java.io.RandomAccessFile;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Reads the codecs of real MP4 and MKV fixtures (dev/mkv-fixtures.sh --tiny), and of a file that is neither
 * (docs/plans/2026-12-18-screens-that-cannot-play.md, verification step 1).
 */
public class VideoCodecsTest {
    private static VideoCodecs read(String resource) throws Exception {
        URL url = VideoCodecsTest.class.getClassLoader().getResource(resource);
        assertNotNull(resource + " is a committed fixture", url);
        try (RandomAccessFile file = new RandomAccessFile(new File(url.toURI()), "r"); FileChannel in = file.getChannel()) {
            return VideoCodecs.read(in, resource.substring(resource.lastIndexOf('/') + 1));
        }
    }
    private static void reads(String resource, String video, String audio) throws Exception {
        VideoCodecs codecs = read(resource);
        assertEquals(resource + ": video", video, codecs.video); assertEquals(resource + ": audio", audio, codecs.audio);
    }

    @Test public void mp4() throws Exception {
        reads("codec-fixtures/h264_aac.mp4", "video/avc", "audio/mp4a-latm");
        reads("codec-fixtures/hevc_aac.mp4", "video/hevc", "audio/mp4a-latm");
        reads("codec-fixtures/h264_ac3.mp4", "video/avc", "audio/ac3");
        reads("codec-fixtures/h264_eac3.mp4", "video/avc", "audio/eac3");
    }

    @Test public void mkv() throws Exception {
        reads("mkv-fixtures/h264_aac.mkv", "video/avc", "audio/mp4a-latm");
        reads("mkv-fixtures/hevc_aac.mkv", "video/hevc", "audio/mp4a-latm");
        reads("mkv-fixtures/h264_ac3.mkv", "video/avc", "audio/ac3");
        reads("mkv-fixtures/h264_eac3.mkv", "video/avc", "audio/eac3");
        reads("mkv-fixtures/h264_aac_live.mkv", "video/avc", "audio/mp4a-latm");   // unknown-size Segment
        reads("mkv-fixtures/h264_aac_srt.mkv", "video/avc", "audio/mp4a-latm");    // a subtitle track is passed over
    }

    @Test public void anUnreadableFileIsUnknown() throws Exception {
        File junk = File.createTempFile("not-a-video", ".mp4"); junk.deleteOnExit();
        Files.write(junk.toPath(), "this is not a video, only some words that are long enough".getBytes());
        for (String name : new String[]{"not-a-video.mp4", "not-a-video.mkv", "not-a-video.avi"})
            try (RandomAccessFile file = new RandomAccessFile(junk, "r"); FileChannel in = file.getChannel()) {
                VideoCodecs codecs = VideoCodecs.read(in, name);
                assertNull(name, codecs.video); assertNull(name, codecs.audio);
            }
        File empty = File.createTempFile("empty", ".mkv"); empty.deleteOnExit();
        try (RandomAccessFile file = new RandomAccessFile(empty, "r"); FileChannel in = file.getChannel()) { assertNull(VideoCodecs.read(in, "empty.mkv").video); }
    }

    @Test public void namesPeopleKnow() {
        assertEquals("H.265", VideoCodecs.label("video/hevc"));
        assertEquals("H.264", VideoCodecs.label("video/avc"));
        assertEquals("Dolby Digital", VideoCodecs.label("audio/ac3"));
        assertEquals("Dolby Digital Plus", VideoCodecs.label("audio/eac3"));
    }
}
