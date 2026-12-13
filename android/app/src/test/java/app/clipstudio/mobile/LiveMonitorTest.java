package app.clipstudio.mobile;

import static org.junit.Assert.*;

import java.util.Arrays;
import org.junit.Test;

public class LiveMonitorTest {
    @Test public void burstAboveSteadyChatIsSpike() { int[] h = new int[30]; Arrays.fill(h, 3); assertTrue(LiveMonitor.isSpike(h, 20)); }
    @Test public void tooLittleChatHistoryIsNotSpike() { int[] h = new int[30]; h[0] = 1; h[1] = 1; assertFalse(LiveMonitor.isSpike(h, 20)); }
    @Test public void fewMessagesAreNotSpike() { int[] h = new int[30]; Arrays.fill(h, 1); assertFalse(LiveMonitor.isSpike(h, 7)); }
    @Test public void ordinaryVariationIsNotSpike() { int[] h = new int[30]; for (int i = 0; i < h.length; i++) h[i] = i % 2 == 0 ? 10 : 20; assertFalse(LiveMonitor.isSpike(h, 25)); }
    @Test public void parsesTwitchChannelLinks() {
        assertEquals("somechannel", LiveMonitor.channel("https://www.twitch.tv/SomeChannel"));
        assertEquals("some_channel", LiveMonitor.channel("https://twitch.tv/some_channel/"));
        assertNull(LiveMonitor.channel("https://www.youtube.com/live/abc"));
        assertNull(LiveMonitor.channel("http://www.twitch.tv/somechannel"));
    }
    @Test public void parsesYouTubeLiveLinks() {
        assertEquals("dQw4w9WgXcQ", LiveMonitor.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10"));
        assertEquals("dQw4w9WgXcQ", LiveMonitor.videoId("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", LiveMonitor.videoId("https://www.youtube.com/live/dQw4w9WgXcQ"));
        assertNull(LiveMonitor.videoId("https://www.youtube.com/@somechannel/live"));
    }
    @Test public void recognisesWhichSiteALinkBelongsTo() {
        assertEquals(LiveMonitor.TWITCH, LiveMonitor.site("https://www.twitch.tv/somechannel"));
        assertEquals(LiveMonitor.YOUTUBE, LiveMonitor.site("https://youtu.be/dQw4w9WgXcQ"));
        assertEquals(LiveMonitor.YOUTUBE, LiveMonitor.site("https://www.youtube.com/@somechannel/live"));
        assertNull(LiveMonitor.site("https://example.com/video"));
    }
    @Test public void countsYouTubeChatMessagesAndFindsNextPage() {
        String json = "{\"continuationContents\":{\"liveChatContinuation\":{"
            + "\"actions\":[{\"addChatItemAction\":{\"item\":{}}},{\"addChatItemAction\":{\"item\":{}}},{\"markChatItemAsDeletedAction\":{}}],"
            + "\"continuations\":[{\"invalidationContinuationData\":{\"continuation\":\"next-page\"}}]}}}";
        LiveMonitor.ChatPage page = LiveMonitor.parseChat(json);
        assertEquals(2, page.messages());
        assertEquals("next-page", page.next());
    }
    @Test public void endedYouTubeChatHasNoNextPage() {
        String json = "{\"continuationContents\":{\"liveChatContinuation\":{\"actions\":[]}}}";
        assertNull(LiveMonitor.parseChat(json).next());
    }
}
