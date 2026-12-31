package com.sandy.arttutor.media;

import com.sandy.arttutor.image.Pictures ;
import org.junit.Assume ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.concurrent.CancellationException ;

import static org.junit.Assert.* ;

public class MediaTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;

    @Test
    public void links() {
        assertEquals( "https://youtu.be/abc", VideoSite.checkLink( "  https://youtu.be/abc " ) ) ;
        for( String bad : new String[]{ null, "", "youtube.com/x", "--exec=rm", "file:///etc/passwd", "https://" } ) {
            assertThrows( IllegalArgumentException.class, () -> VideoSite.checkLink( bad ) ) ;
        }
    }

    @Test
    public void lookUpAnswer() throws IOException {
        VideoSite.Info i = VideoSite.parse( "{\"webpage_url\":\"https://a\",\"title\":\"T\",\"uploader\":\"U\",\"duration\":12.5,\"width\":1920,\"height\":1080}" ) ;
        assertEquals( new VideoSite.Info( "https://a", "T", "U", 12.5, 1920, 1080 ), i ) ;
        assertThrows( IOException.class, () -> VideoSite.parse( "{\"title\":\"A playlist\",\"entries\":[]}" ) ) ;
    }

    @Test
    public void runsProgramsAndReportsFailure() throws IOException {
        List<String> lines = new ArrayList<>() ;
        Tools.run( List.of( "sh", "-c", "echo one; echo two" ), lines::add, () -> false ) ;
        assertEquals( List.of( "one", "two" ), lines ) ;
        IOException e = assertThrows( IOException.class, () -> Tools.run( List.of( "sh", "-c", "echo sorry >&2; exit 3" ), l -> {}, () -> false ) ) ;
        assertEquals( "sorry", e.getMessage() ) ;
        assertThrows( IOException.class, () -> Tools.run( List.of( "no-such-program-here" ), l -> {}, () -> false ) ) ;
        long t = System.nanoTime() ;
        assertThrows( CancellationException.class, () -> Tools.run( List.of( "sleep", "20" ), l -> {}, () -> true ) ) ;
        assertTrue( System.nanoTime() - t < 5e9 ) ;
    }

    @Test
    public void scansAndGrabs() throws IOException {
        try { Tools.find( "ffmpeg" ) ; }
        catch( IOException e ) { Assume.assumeNoException( e ) ; }
        File v = new File( tmp.getRoot(), "a.mp4" ) ;
        Tools.run( List.of( "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc=s=640x360:r=10:d=12", "-pix_fmt", "yuv420p", v.getPath() ), l -> {}, () -> false ) ;
        assertEquals( 12, Video.duration( v ), 0.2 ) ;
        File dir = new File( tmp.getRoot(), "scan" ) ;
        Video.scan( v, 5, 12, dir, p -> {}, () -> false ) ;
        assertEquals( 3, dir.list().length ) ;
        assertEquals( Video.THUMB_WIDTH, Pictures.read( new File( dir, "00002.jpg" ) ).getWidth() ) ;
        File png = new File( tmp.getRoot(), "full/x.png" ) ;
        Video.grab( v, 5, png, () -> false ) ;
        assertEquals( 640, Pictures.read( png ).getWidth() ) ;
    }
}
