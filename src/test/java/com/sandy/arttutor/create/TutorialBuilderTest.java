package com.sandy.arttutor.create;

import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft.Frame ;
import com.sandy.arttutor.image.Pictures ;
import com.sandy.arttutor.io.DraftFile ;
import com.sandy.arttutor.io.PaintingsFile ;
import com.sandy.arttutor.io.Workspace ;
import org.junit.Before ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.concurrent.CancellationException ;

import static org.junit.Assert.* ;

public class TutorialBuilderTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;
    private Draft d ;

    @Before
    public void draft() throws Exception {
        d = new Draft( tmp.getRoot(), "Barn", new Source( "https://x.y", "Me", "source/a.mp4", 60 ) ) ;
        d.toggleReference( d.frame( 0 ) ) ;
        d.toggleFinished( d.frame( 4 ) ) ;
        d.frame( 0 ).referenceQuad = Quad.rect( 0, 0, 200, 100 ) ;
        d.frame( 4 ).finalQuad     = Quad.rect( 10, 10, 150, 80 ) ;
        for( int i = 2; i <= 4; i++ ) {
            Frame f = d.frame( i ) ;
            f.keep = true ;
            f.quad = Quad.rect( 10 + i, 10, 120 + i, 80 ) ;
        }
        for( Frame f : d.touched() ) Pictures.writePng( new BufferedImage( 200, 100, BufferedImage.TYPE_INT_RGB ), d.fullFrame( f.time ) ) ;
        DraftFile.write( d ) ;
    }

    @Test
    public void buildsATutorialAndClearsUp() throws Exception {
        d.setKeepFullFrames( true ) ;
        Tutorial t = TutorialBuilder.build( d, p -> {}, () -> false ) ;
        Tutorial read = Workspace.entry( tmp.getRoot() ).tutorial() ;      // its corners are rounded in the file
        assertEquals( t.stages().stream().map( Tutorial.Picture::image ).toList(), read.stages().stream().map( Tutorial.Picture::image ).toList() ) ;
        assertEquals( t.source(), read.source() ) ;
        assertEquals( 3, t.stages().size() ) ;
        for( Tutorial.Picture p : t.stages() ) {
            BufferedImage i = Pictures.read( new File( tmp.getRoot(), p.image() ) ) ;
            assertEquals( "one size", 119, i.getWidth() ) ;
            assertEquals( 76, i.getHeight() ) ;
        }
        assertEquals( "frames/final-00-20.png", t.finished().image() ) ;
        assertEquals( 4, new File( tmp.getRoot(), "frames-original" ).list().length ) ;
        assertFalse( DraftFile.in( tmp.getRoot() ).exists() ) ;
        assertFalse( d.workDir().exists() ) ;
    }

    @Test
    public void buildsATutorialWithoutAnOriginal() throws Exception {
        d.toggleReference( d.frame( 0 ) ) ;
        assertNotNull( "it may only have been forgotten", d.missingPicks() ) ;
        d.setNoReference( true ) ;
        Tutorial t = TutorialBuilder.build( d, p -> {}, () -> false ) ;
        assertNull( t.reference() ) ;
        assertEquals( "frames/final-00-20.png", t.finished().image() ) ;
        assertEquals( 3, t.stages().size() ) ;
        Workspace.Entry e = Workspace.entry( tmp.getRoot() ) ;
        assertEquals( Workspace.State.READY, e.state() ) ;
        assertNull( e.tutorial().reference() ) ;
        assertEquals( 4, new File( tmp.getRoot(), "frames" ).list().length ) ;
    }

    @Test
    public void stoppingLeavesTheDraft() {
        assertThrows( CancellationException.class, () -> TutorialBuilder.build( d, p -> {}, () -> true ) ) ;
        assertEquals( Workspace.State.UNFINISHED, Workspace.entry( tmp.getRoot() ).state() ) ;
        assertFalse( new File( tmp.getRoot(), "frames" ).exists() ) ;
    }

    @Test
    public void picksSurviveAnotherScan() {
        d.frame( 3 ).moveTo( 15.8 ) ;
        d.rescanned( 2 ) ;
        assertNull( d.missingPicks() ) ;
        assertEquals( 3, d.stages().size() ) ;
        assertEquals( 15.8, d.stages().get( 1 ).time, 0 ) ;
        assertEquals( 10, d.frame( 5 ).time, 0 ) ;
        assertNotNull( d.stages().get( 0 ).quad ) ;
    }

    @Test
    public void theSketchIsAStageAndIsRemembered() throws Exception {
        d.toggleSketch( d.frame( 3 ) ) ;
        d.toggleSketch( d.frame( 2 ) ) ;
        assertTrue( "the one before is still a stage", d.frame( 3 ).keep && !d.frame( 3 ).sketch ) ;
        DraftFile.write( d ) ;
        d = DraftFile.read( tmp.getRoot() ) ;
        d.rescanned( 2.5 ) ;
        assertEquals( 10, d.sketch().time, 0 ) ;
        Tutorial t = TutorialBuilder.build( d, p -> {}, () -> false ) ;
        assertEquals( 3, t.stages().size() ) ;
        assertEquals( t.stages().get( 0 ).image(), PaintingsFile.read( tmp.getRoot() ).sketch() ) ;
    }
}
