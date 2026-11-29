package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.core.Position;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MaiaEngineAndSettingsTest {

    @Test
    void detectsEloFromMaiaWeightsFilenameAndDefaultsCleanly() {
        assertEquals(1100, MaiaLocator.detectEloFromWeightsName("maia-1100.pb.gz"));
        assertEquals(1500, MaiaLocator.detectEloFromWeightsName("MAIA_1500_rapid.pb.gz"));
        assertEquals(1900, MaiaLocator.detectEloFromWeightsName("C:\\Program Files\\Maia Weights\\maia-1900.pb.gz"));
        assertEquals(1500, MaiaLocator.detectEloFromWeightsName("custom_human_net.pb.gz"));
    }

    @Test
    void maiaUciHandshakePreservesSpacesInWindowsWeightsPathAndUsesGoNodesOne() throws Exception {
        ByteArrayOutputStream sentBytes = new ByteArrayOutputStream();
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(sentBytes, StandardCharsets.UTF_8));
        String fakeResponses = String.join("\n",
                "id name Lc0 v0.31.2",
                "uciok",
                "readyok",
                "info depth 1 nodes 1 score cp 22 pv e2e4",
                "bestmove e2e4"
        ) + "\n";
        BufferedReader reader = new BufferedReader(new StringReader(fakeResponses));

        Path spacedWeights = Path.of("C:\\Program Files\\Maia Models\\maia-1500.pb.gz");
        String engineName = MaiaUciEngine.performHandshakeOverStreams(
                reader, writer, spacedWeights
        );
        String moveUci = MaiaUciEngine.queryNodesOneOverStreams(
                reader, writer, Position.initial()
        );

        assertEquals("Lc0 v0.31.2", engineName);
        assertEquals("e2e4", moveUci);
        String transcript = sentBytes.toString(StandardCharsets.UTF_8);
        assertTrue(transcript.contains("setoption name WeightsFile value " + spacedWeights));
        assertTrue(transcript.contains("go nodes 1"));
    }

    @Test
    void appSettingsMaiaDraftSyncDetectsChangesOnlyWhenModified() {
        AppSettings s = new AppSettings();
        assertTrue(s.applyMaiaDraftIfChanged("  D:\\lc0\\lc0.exe ", " D:\\lc0\\maia-1400.pb.gz "));
        assertEquals("D:\\lc0\\lc0.exe", s.getMaiaLc0Path());
        assertEquals("D:\\lc0\\maia-1400.pb.gz", s.getMaiaWeightsPath());
        assertFalse(s.applyMaiaDraftIfChanged("D:\\lc0\\lc0.exe", "D:\\lc0\\maia-1400.pb.gz"));
    }

    @Test
    void queryNodesOneThrowsIoExceptionWhenLc0CrashesAtEofBeforeBestmoveAndTimeoutGuardsHang() {
        ByteArrayOutputStream sentBytes = new ByteArrayOutputStream();
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(sentBytes, StandardCharsets.UTF_8));
        // Lc0 crashes mid-search on corrupt weights before emitting "bestmove"
        BufferedReader crashedReader = new BufferedReader(new StringReader("error loading weights\n"));

        assertThrows(IOException.class, () ->
                MaiaUciEngine.queryNodesOneOverStreams(crashedReader, writer, Position.initial()),
                "EOF before bestmove must throw IOException rather than silently returning null"
        );

        assertThrows(IOException.class, () ->
                MaiaUciEngine.runWithTimeout(() -> {
                    Thread.sleep(1_500);
                    return "never";
                }, 60, "Timed out waiting for non-UCI binary"),
                "Non-UCI binary hang must abort cleanly with IOException within timeout"
        );
    }
}
