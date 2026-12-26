package com.apex.client.rehearse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ApexEditProjectTest {
    @TempDir
    Path tempDir;

    private ApexEditProject openProject() throws IOException {
        Path source = tempDir.resolve("test-recording.apexreplay");
        Files.writeString(source, "APXR fixture marker");
        return ApexEditProject.openInDirectory(source, 4_000L, tempDir.resolve("projects"));
    }

    @Test
    void cameraKeyframesInterpolatePositionAndShortestYawPath() throws IOException {
        ApexEditProject project = openProject();
        ReplayCamera camera = new ReplayCamera();

        camera.setPose(0, 0, 0, 179, 0, 0, 70);
        ApexEditProject.CameraKeyframe first = project.addKeyframe(0L, camera);
        first.interpolation = ApexEditProject.Interpolation.LINEAR;

        camera.setPose(10, 4, -2, -179, 20, 0, 90);
        project.addKeyframe(1_000L, camera);

        ApexEditProject.CameraPose middle = project.cameraAt(500L, camera);
        assertEquals(5.0, middle.x(), 0.0001);
        assertEquals(2.0, middle.y(), 0.0001);
        assertEquals(-1.0, middle.z(), 0.0001);
        assertTrue(Math.abs(Math.abs(middle.yaw()) - 180.0f) < 0.01f,
                "Yaw should interpolate through the short 2-degree arc, not spin 358 degrees.");
        assertEquals(80.0f, middle.fov(), 0.001f);
    }

    @Test
    void interpolationModesProduceBoundedMonotonicProgress() throws IOException {
        ApexEditProject project = openProject();
        ReplayCamera camera = new ReplayCamera();
        camera.setPose(0, 0, 0, 0, 0, 0, 70);
        ApexEditProject.CameraKeyframe first = project.addKeyframe(0L, camera);
        camera.setPose(100, 0, 0, 0, 0, 0, 70);
        project.addKeyframe(1_000L, camera);

        for (ApexEditProject.Interpolation mode : ApexEditProject.Interpolation.values()) {
            first.interpolation = mode;
            ApexEditProject.CameraPose early = project.cameraAt(250L, camera);
            ApexEditProject.CameraPose middle = project.cameraAt(500L, camera);
            ApexEditProject.CameraPose late = project.cameraAt(750L, camera);
            assertTrue(early.x() >= 0.0 && early.x() <= 100.0);
            assertTrue(middle.x() >= early.x() && middle.x() <= 100.0);
            assertTrue(late.x() >= middle.x() && late.x() <= 100.0);
            assertEquals(0.0, project.cameraAt(0L, camera).x(), 0.0001);
            assertEquals(100.0, project.cameraAt(1_000L, camera).x(), 0.0001);
        }
    }

    @Test
    void clipSplitCombineAndUndoRedoRemainNonDestructive() throws IOException {
        ApexEditProject project = openProject();
        ApexEditProject.VideoClip original = project.videoClips().get(0);
        assertEquals(4_000L, original.durationMillis());

        ApexEditProject.VideoClip second = project.splitVideoClip(original, 1_500L);
        assertNotNull(second);
        assertEquals(2, project.videoClips().size());
        assertEquals(1_500L, original.sourceOutMillis);
        assertEquals(1_500L, second.sourceInMillis);
        assertEquals(1_500L, second.timelineStartMillis);

        assertTrue(project.combineWithNext(original));
        assertEquals(1, project.videoClips().size());
        assertEquals(4_000L, original.sourceOutMillis);

        assertTrue(project.undo());
        assertEquals(2, project.videoClips().size());
        assertTrue(project.redo());
        assertEquals(1, project.videoClips().size());

        assertTrue(Files.exists(project.sourceFile()));
        assertEquals("APXR fixture marker", Files.readString(project.sourceFile()),
                "Editing operations must never rewrite the APXR source.");
    }

    @Test
    void projectSidecarPersistsKeyframesTitlesAudioAndGrading() throws IOException {
        ApexEditProject project = openProject();
        ReplayCamera camera = new ReplayCamera();
        camera.setPose(1.5, 2.5, 3.5, 10, 20, 4, 85);
        project.addKeyframe(750L, camera);

        ApexEditProject.TextOverlay title = project.addTextOverlay(1_000L);
        title.text = "Apex Studio";
        title.animation = ApexEditProject.TextAnimation.SLIDE;
        title.watermark = true;

        ApexEditProject.AudioTrack audio = project.addAudioTrack(
                tempDir.resolve("score.wav").toString(), 2_500L);
        audio.volume = 0.65f;
        audio.muted = true;

        project.visual().brightness = 1.25f;
        project.visual().aspectRatio = "9:16";
        project.setPixelsPerSecond(60.0);
        project.setSnapping(false);
        project.save();

        ApexEditProject reopened = ApexEditProject.openInDirectory(
                project.sourceFile(), 4_000L, project.projectFile().getParent());

        assertEquals(1, reopened.cameraKeyframes().size());
        assertEquals(1, reopened.textOverlays().size());
        assertEquals("Apex Studio", reopened.textOverlays().get(0).text);
        assertEquals(ApexEditProject.TextAnimation.SLIDE,
                reopened.textOverlays().get(0).animation);
        assertTrue(reopened.textOverlays().get(0).watermark);
        assertEquals(1, reopened.audioTracks().size());
        assertEquals(0.65f, reopened.audioTracks().get(0).volume, 0.001f);
        assertTrue(reopened.audioTracks().get(0).muted);
        assertEquals(1.25f, reopened.visual().brightness, 0.001f);
        assertEquals("9:16", reopened.visual().aspectRatio);
        assertEquals(60.0, reopened.pixelsPerSecond(), 0.001);
        assertFalse(reopened.snapping());
    }

    @Test
    void keyframeDuplicateAndHistoryRestoreExpectedState() throws IOException {
        ApexEditProject project = openProject();
        ReplayCamera camera = new ReplayCamera();
        camera.setPose(2, 3, 4, 5, 6, 7, 80);
        ApexEditProject.CameraKeyframe first = project.addKeyframe(500L, camera);
        ApexEditProject.CameraKeyframe copy = project.duplicateKeyframe(first);

        assertEquals(2, project.cameraKeyframes().size());
        assertNotEquals(first.id, copy.id);
        assertEquals(1_000L, copy.timeMillis);

        assertTrue(project.undo());
        assertEquals(1, project.cameraKeyframes().size());
        assertTrue(project.redo());
        assertEquals(2, project.cameraKeyframes().size());
    }
}