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

    @Test
    public void readsPreviewSheets() throws Exception {
        String f = "{\"format_id\":\"sb%d\",\"width\":%d,\"fps\":0.1,\"rows\":2,\"columns\":3,\"fragments\":[{\"url\":\"https://a/%d\"},{\"url\":\"https://b\"}]}" ;
        var l = VideoSite.sheets( "{\"formats\":[" + String.format( f, 1, 80, 1 ) + "," + String.format( f, 0, 320, 0 ) + ",{\"format_id\":\"22\",\"width\":1920}]}" ) ;
        assertEquals( 2, l.size() ) ;
        assertEquals( "the largest", "https://a/0", l.get( 0 ).url() ) ;
        assertEquals( 60, l.get( 1 ).start(), 1e-6 ) ;
        assertTrue( VideoSite.sheets( "{}" ).isEmpty() ) ;
        var img = new java.awt.image.BufferedImage( 480, 180, java.awt.image.BufferedImage.TYPE_INT_RGB ) ;
        img.setRGB( 170, 95, 0xFF0000 ) ;
        var shots = VideoSite.cut( img, l.get( 0 ), 100 ) ;
        assertEquals( 6, shots.size() ) ;
        assertEquals( 40, shots.get( 4 ).time(), 1e-6 ) ;
        assertEquals( 0xFF0000, shots.get( 4 ).image().getRGB( 10, 5 ) & 0xFFFFFF ) ;
        assertEquals( "ends with the video", 4, VideoSite.cut( img, l.get( 1 ), 95 ).size() ) ;
        var oneRow = VideoSite.cut( img.getSubimage( 0, 0, 480, 90 ), l.get( 1 ), 85 ) ;
        assertEquals( 3, oneRow.size() ) ;
        assertEquals( 90, oneRow.get( 0 ).image().getHeight() ) ;
    }

    @Test
    public void namesFromDownloadedFiles() {
        assertEquals( "https://www.youtube.com/watch?v=-_ID_pkWqAg", VideoSite.linkFromName( "Ocean Waves [-_ID_pkWqAg].mp4" ) ) ;
        assertNull( VideoSite.linkFromName( "Ocean Waves [part two].mp4" ) ) ;
        assertEquals( "Ocean Waves", VideoSite.titleFromName( "Ocean Waves [-_ID_pkWqAg].mp4" ) ) ;
        assertEquals( "Barn v1.2", VideoSite.titleFromName( "Barn_v1.2.webm" ) ) ;
    }

    @Test
    public void bringsAVideoIn() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory( "bring" ) ;
        java.io.File from = dir.resolve( "a.mp4" ).toFile(), to = dir.resolve( "source/b.mp4" ).toFile(), moved = dir.resolve( "source/c.mp4" ).toFile() ;
        byte[] data = new byte[3_000_000] ;
        new java.util.Random( 1 ).nextBytes( data ) ;
        java.nio.file.Files.write( from.toPath(), data ) ;
        assertThrows( java.util.concurrent.CancellationException.class, () -> Video.bring( from, to, false, p -> {}, () -> true ) ) ;
        assertEquals( "nothing half done is left", 0, to.getParentFile().list().length ) ;
        Video.bring( from, to, false, p -> {}, () -> false ) ;
        assertTrue( from.isFile() ) ;
        assertArrayEquals( data, java.nio.file.Files.readAllBytes( to.toPath() ) ) ;
        assertThrows( java.io.IOException.class, () -> Video.bring( from, to, true, p -> {}, () -> false ) ) ;
        assertTrue( "kept when it can't be moved", from.isFile() ) ;
        Video.bring( from, moved, true, p -> {}, () -> false ) ;
        assertFalse( from.exists() ) ;
        assertArrayEquals( data, java.nio.file.Files.readAllBytes( moved.toPath() ) ) ;
        for( java.io.File f : new java.io.File[]{ to, moved, to.getParentFile(), dir.toFile() } ) assertTrue( f.delete() ) ;
    }

    @Test
    public void frameRatesAndVolume() {
        assertEquals( 29.97, Video.rate( "30000/1001" ), 0.001 ) ;
        assertEquals( 0, Video.rate( "0/0" ), 0 ) ;
        assertEquals( 0, Video.rate( null ), 0 ) ;
        byte[] b = { (byte) 0x18, (byte) 0xFC, (byte) 0xE8, 3 } ;       // −1000 and 1000
        assertEquals( "", VideoPlayer.tempo( 1 ) ) ;
        assertEquals( ",atempo=1.500", VideoPlayer.tempo( 1.5 ) ) ;
        assertEquals( "a quarter is half of a half", ",atempo=0.5,atempo=0.500", VideoPlayer.tempo( 0.25 ) ) ;
        VideoPlayer.louder( b, 4, 0.5 ) ;
        assertArrayEquals( new byte[]{ 6, -1, (byte) 250, 0 }, b ) ;    // a quarter of each
    }
}
