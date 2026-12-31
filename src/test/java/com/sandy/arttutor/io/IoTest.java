package com.sandy.arttutor.io;

import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.core.Tutorial.Source ;
import com.sandy.arttutor.create.Draft ;
import com.sandy.arttutor.create.Draft.Frame ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.List ;

import static org.junit.Assert.* ;

public class IoTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;

    private static final Tutorial T = new Tutorial( "Barn", new Source( "https://x.y/z", "Someone", "source/a.mp4", 61.5 ),
            new Picture( "frames/original-00-00.png", 0, Quad.rect( 1, 2, 30, 40 ) ), null,
            List.of( new Picture( "frames/00-05.png", 5, null ), new Picture( "frames/00-10.png", 10, Quad.rect( 1.5, 2, 30, 40 ) ) ) ) ;

    @Test
    public void tutorialRoundTrip() throws IOException {
        TutorialFile.write( tmp.getRoot(), T ) ;
        assertEquals( T, TutorialFile.read( tmp.getRoot() ) ) ;
    }

    @Test
    public void rejectsImagesOutsideTheFolder() throws IOException {
        for( String bad : new String[]{ "../x.png", "/etc/x.png", "a/../../x.png" } ) {
            Files.writeString( TutorialFile.in( tmp.getRoot() ).toPath(),
                               "{\"version\":1,\"title\":\"t\",\"stages\":[{\"image\":\"" + bad + "\",\"time\":1}]}" ) ;
            assertThrows( bad, IOException.class, () -> TutorialFile.read( tmp.getRoot() ) ) ;
        }
    }

    @Test
    public void draftRoundTrip() throws IOException {
        Draft d = new Draft( tmp.getRoot(), "Barn", T.source() ) ;
        d.setInterval( 3 ) ;
        d.setStep( 3 ) ;
        d.setTrim( 4.5 ) ;
        d.setKeepFullFrames( true ) ;
        Frame f = d.frame( 2 ) ;
        f.keep = true ;
        f.moveTo( 6.4 ) ;
        f.quad = Quad.rect( 5, 6, 70, 80 ) ;
        f.anchor = true ;
        d.toggleReference( d.frame( 0 ) ) ;
        d.frame( 0 ).referenceChecked = true ;
        d.toggleFinished( d.frame( 0 ) ) ;
        d.frame( 9 ) ;                          // only looked at: not saved
        DraftFile.write( d ) ;
        Draft r = DraftFile.read( tmp.getRoot() ) ;
        assertEquals( 2, r.touched().size() ) ;
        assertEquals( 6.4, r.frame( 2 ).time, 0 ) ;
        assertEquals( f.quad, r.frame( 2 ).quad ) ;
        assertTrue( r.frame( 2 ).anchor && r.frame( 0 ).reference && r.keepFullFrames() ) ;
        assertTrue( r.frame( 0 ).referenceChecked ) ;
        assertEquals( "Check the crop of the final painting", r.missingChecks() ) ;
        r.frame( 0 ).finalChecked = true ;
        assertNull( r.missingChecks() ) ;
        r.frame( 0 ).moveTo( 1 ) ;               // another picture: look again
        assertEquals( "Check the crops of the original and the final painting", r.missingChecks() ) ;
        assertFalse( r.isNoReference() ) ;
        r.setNoReference( true ) ;
        DraftFile.write( r ) ;
        r = DraftFile.read( tmp.getRoot() ) ;
        assertTrue( r.isNoReference() && r.reference() == null ) ;
        assertNull( "it was left out on purpose", r.missingPicks() ) ;
        assertEquals( "Check the crop of the final painting", r.missingChecks() ) ;
        assertEquals( 4.5, r.trim(), 0 ) ;
        assertEquals( 3, r.step() ) ;
        assertEquals( T.source(), r.source() ) ;
    }

    @Test
    public void workspaceListsEachKindOfFolder() throws IOException {
        Workspace w = new Workspace( tmp.getRoot() ) ;
        assertTrue( w.list().isEmpty() ) ;
        for( String n : new String[]{ "b-ready", "a-draft", "c-broken", "d-other" } ) assertTrue( new File( w.tutorialsDir(), n ).mkdirs() ) ;
        TutorialFile.write( new File( w.tutorialsDir(), "b-ready" ), T ) ;
        DraftFile.write( new Draft( new File( w.tutorialsDir(), "a-draft" ), "Apples", T.source() ) ) ;
        Files.writeString( new File( w.tutorialsDir(), "c-broken/tutorial.json" ).toPath(), "{ oops" ) ;
        List<Entry> l = w.list() ;
        assertEquals( List.of( State.UNFINISHED, State.READY, State.BROKEN ), l.stream().map( Entry::state ).toList() ) ;
        assertEquals( new File( w.tutorialsDir(), "b-ready/frames/00-05.png" ), l.get( 1 ).file( T.stages().get( 0 ) ) ) ;
        assertNotNull( l.get( 2 ).problem() ) ;
    }

    @Test
    public void slugs() {
        assertEquals( "lighthouse-in-a-stormy-sea", Workspace.slug( "Lighthouse in a Stormy Sea!" ) ) ;
        assertEquals( "cafe-a-paris", Workspace.slug( " Café à Paris " ) ) ;
        assertEquals( "", Workspace.slug( "…" ) ) ;
        assertTrue( Workspace.slug( "very long words ".repeat( 9 ) ).length() <= 48 ) ;
    }

    @Test
    public void extrasCanGoAndTheTutorialStays() throws IOException {
        File f = tmp.newFolder( "barn" ) ;
        Tutorial t = new Tutorial( "Barn", new Tutorial.Source( "https://x.y", "Me", "source/a.mp4", 60 ), null, null,
                java.util.List.of( new Picture( "frames/1.png", 1, null ), new Picture( "frames-original/2.png", 2, null ) ) ) ;
        TutorialFile.write( f, t ) ;
        for( String n : new String[]{ "archive/old/x.txt", "source/a.mp4", "frames/1.png", "frames-original/2.png" } ) {
            File x = new File( f, n ) ;
            x.getParentFile().mkdirs() ;
            java.nio.file.Files.write( x.toPath(), new byte[500] ) ;
        }
        var l = Extras.of( Workspace.entry( f ) ) ;
        assertEquals( "not the folder a picture is in", java.util.List.of( Extras.Kind.ARCHIVE, Extras.Kind.VIDEO ), l.stream().map( Extras.Extra::kind ).toList() ) ;
        assertEquals( 500, l.get( 0 ).bytes() ) ;
        assertThrows( IOException.class, () -> Extras.remove( Workspace.entry( f ), l.get( 1 ), x -> false ) ) ;
        assertEquals( "source/a.mp4", TutorialFile.read( f ).source().video() ) ;
        Extras.remove( Workspace.entry( f ), l.get( 1 ), x -> x.renameTo( new File( tmp.getRoot(), "trash" ) ) ) ;
        assertNull( TutorialFile.read( f ).source().video() ) ;
        assertEquals( "https://x.y", TutorialFile.read( f ).source().url() ) ;
        assertEquals( 2, TutorialFile.read( f ).stages().size() ) ;
    }

    @Test
    public void aDraftKeepsWhereThePaintingIs() throws Exception {
        Draft d = new Draft( tmp.getRoot(), "Barn", T.source() ) ;
        Frame byHand = d.frame( 3 ), found = d.frame( 4 ) ;
        byHand.keep = found.keep = byHand.anchor = true ;
        byHand.quad = found.quad = com.sandy.arttutor.core.Quad.rect( 1, 2, 300, 200 ) ;
        com.sandy.arttutor.core.Quad q = com.sandy.arttutor.core.Quad.rect( 10, 20, 300, 200 ) ;
        d.setArea( q, 42.5 ) ;
        assertNotNull( "set by hand", byHand.quad ) ;
        assertNull( "to be found again", found.quad ) ;
        DraftFile.write( d ) ;
        Draft r = DraftFile.read( tmp.getRoot() ) ;
        assertEquals( q, r.area() ) ;
        assertEquals( 42.5, r.areaTime(), 0 ) ;
        assertNotNull( r.frame( 3 ).quad ) ;
    }
}
