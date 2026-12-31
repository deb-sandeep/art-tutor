package com.sandy.arttutor.image;

import com.sandy.arttutor.core.Homography ;
import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.create.PaperFollower ;
import com.sandy.arttutor.create.PaperFollower.Found ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Random ;

import static org.junit.Assert.* ;

public class ImageTest {

    @Rule public final TemporaryFolder tmp = new TemporaryFolder() ;

    private static final Quad PAPER = Quad.of( List.of( new Pt( 260, 90 ), new Pt( 800, 110 ), new Pt( 790, 450 ), new Pt( 245, 430 ) ) ) ;

    @Test
    public void cutStraightensThePaper() {
        BufferedImage f = new BufferedImage( 400, 300, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = f.createGraphics() ;
        g.setColor( Color.BLUE ) ;
        g.fillRect( 0, 0, 400, 300 ) ;
        g.setColor( Color.RED ) ;
        g.fillPolygon( new int[]{ 100, 300, 290, 90 }, new int[]{ 50, 60, 200, 190 }, 4 ) ;
        g.dispose() ;
        Quad q = Quad.of( List.of( new Pt( 100, 50 ), new Pt( 300, 60 ), new Pt( 290, 200 ), new Pt( 90, 190 ) ) ).inset( 3 ) ;
        BufferedImage c = PaperCrop.cut( f, q ) ;
        assertEquals( Math.round( q.width() ), c.getWidth() ) ;
        for( int[] p : new int[][]{ { 0, 0 }, { c.getWidth() - 1, 0 }, { 0, c.getHeight() - 1 }, { c.getWidth() - 1, c.getHeight() - 1 }, { 90, 70 } } ) {
            assertEquals( 0xFF0000, c.getRGB( p[0], p[1] ) & 0xFFFFFF ) ;
        }
    }

    @Test
    public void wholeFrameCutChangesNothing() {
        BufferedImage f = scene( 0, Homography.IDENTITY ) ;
        BufferedImage c = PaperCrop.cut( f, Quad.rect( 0, 0, f.getWidth(), f.getHeight() ) ) ;
        for( int i = 5; i < 500; i += 7 ) assertEquals( f.getRGB( i, i ), c.getRGB( i, i ) ) ;
    }

    @Test
    public void boundsTrimBlackBorders() {
        BufferedImage f = new BufferedImage( 1920, 1080, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = f.createGraphics() ;
        g.setColor( Color.LIGHT_GRAY ) ;
        g.fillRect( 300, 160, 1320, 760 ) ;
        g.fillRect( 800, 980, 300, 24 ) ;        // a caption
        g.dispose() ;
        Quad q = PictureBounds.find( f ) ;
        assertEquals( 300, q.topLeft().x(), 3 ) ;
        assertEquals( 160, q.topLeft().y(), 3 ) ;
        assertEquals( 1620, q.bottomRight().x(), 3 ) ;
        assertEquals( 920, q.bottomRight().y(), 3 ) ;
    }

    /** A painting on white paper, with a caption, on black: only the painting is wanted. */
    @Test
    public void boundsTrimAPaleMount() {
        BufferedImage f = new BufferedImage( 1920, 1080, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = f.createGraphics() ;
        g.setColor( new Color( 236, 234, 228 ) ) ;
        g.fillRect( 190, 34, 1540, 1012 ) ;
        g.setColor( Color.DARK_GRAY ) ;
        g.fillRect( 800, 980, 300, 24 ) ;        // a caption on the paper
        painting( g, 292, 142, 1350, 796, new Color( 120, 140, 170 ) ) ;
        assertBounds( 292, 142, 1642, 938, PictureBounds.find( f ) ) ;
        assertTrue( PictureBounds.isTitleCard( f ) ) ;
    }

    /** A pale sky, or a straight horizon under one, is part of the picture and not a mount. */
    @Test
    public void boundsKeepAPaleSky() {
        BufferedImage f = new BufferedImage( 960, 540, BufferedImage.TYPE_INT_RGB ) ;
        painting( f.createGraphics(), 0, 0, 960, 540, new Color( 235, 235, 230 ) ) ;
        assertBounds( 0, 0, 960, 540, PictureBounds.find( f ) ) ;
        assertFalse( PictureBounds.isTitleCard( f ) ) ;
    }

    private static void painting( Graphics2D g, int x, int y, int w, int h, Color sky ) {
        g.setColor( sky ) ;
        g.fillRect( x, y, w, h ) ;
        g.setColor( new Color( 50, 80, 90 ) ) ;
        g.fillRect( x, y + h * 3 / 4, w, h - h * 3 / 4 ) ;
        g.setColor( new Color( 200, 90, 30 ) ) ;
        g.fillRect( x + w / 2, y + h / 5, w / 12, h * 3 / 5 ) ;
    }

    private static void assertBounds( int x0, int y0, int x1, int y1, Quad q ) {
        assertEquals( x0, q.topLeft().x(), 2 ) ;
        assertEquals( y0, q.topLeft().y(), 2 ) ;
        assertEquals( x1, q.bottomRight().x(), 2 ) ;
        assertEquals( y1, q.bottomRight().y(), 2 ) ;
    }

    /** The camera drifts, the painting darkens and a hand crosses it; the corners must still be found. */
    @Test
    public void followsThePaperThroughMovingFrames() throws Exception {
        List<PaperFollower.Item> items = new ArrayList<>() ;
        List<Quad> truth = new ArrayList<>() ;
        for( int i = 0; i < 6; i++ ) {
            Homography m = Homography.between( Quad.rect( 0, 0, 960, 540 ),
                    Quad.of( List.of( new Pt( 3 * i, 2 * i ), new Pt( 960 + 4 * i, i ), new Pt( 960 + 2 * i, 540 + 3 * i ), new Pt( i, 540 + 2 * i ) ) ) ) ;
            File f = tmp.newFile( i + ".png" ) ;
            Pictures.writePng( scene( i, m ), f ) ;
            truth.add( m.map( PAPER ) ) ;
            items.add( new PaperFollower.Item( f, i == 2 ? truth.get( 2 ) : null ) ) ;
        }
        File blank = tmp.newFile( "blank.png" ) ;
        Pictures.writePng( new BufferedImage( 960, 540, BufferedImage.TYPE_INT_RGB ), blank ) ;
        items.add( new PaperFollower.Item( blank, null ) ) ;
        Found[] r = PaperFollower.follow( items, p -> {}, () -> false ) ;
        for( int i = 0; i < 6; i++ ) {
            assertFalse( "frame " + i, r[i].unsure() ) ;
            for( int c = 0; c < 4; c++ ) {
                assertEquals( "frame " + i, 0, truth.get( i ).corners().get( c ).distance( r[i].quad().corners().get( c ) ), 1.5 ) ;
            }
        }
        assertTrue( "nothing to see", r[6].unsure() ) ;
        assertNotNull( r[6].quad() ) ;
    }

    /** A table with clutter, and paper on it with some drawing. */
    private static BufferedImage scene( int stage, Homography move ) {
        BufferedImage i = new BufferedImage( 960, 540, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = i.createGraphics() ;
        g.setRenderingHint( java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setColor( new Color( 90, 70, 60 ) ) ;
        g.fillRect( 0, 0, 960, 540 ) ;
        Random r = new Random( 7 ) ;
        for( int k = 0; k < 260; k++ ) blob( g, move, r, 0, 0, 960, 540, 14 ) ;
        fill( g, move, PAPER, new Color( 240, 238, 230 ) ) ;
        for( int k = 0; k < 160; k++ ) blob( g, move, r, 270, 120, 500, 300, 10 ) ;
        if( stage > 3 ) {
            g.setColor( new Color( 200, 150, 120 ) ) ;
            g.fillOval( 500, 250, 220, 330 ) ;
        }
        g.dispose() ;
        return i ;
    }

    private static void blob( Graphics2D g, Homography m, Random r, double x, double y, double w, double h, double s ) {
        Color c = new Color( r.nextInt( 200 ), r.nextInt( 200 ), r.nextInt( 200 ) ) ;
        fill( g, m, Quad.rect( x + r.nextDouble() * w, y + r.nextDouble() * h, 3 + r.nextDouble() * s, 3 + r.nextDouble() * s ), c ) ;
    }

    private static void fill( Graphics2D g, Homography m, Quad q, Color c ) {
        java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double() ;
        for( Pt a : m.map( q ).corners() ) {
            if( p.getCurrentPoint() == null ) p.moveTo( a.x(), a.y() ) ;
            else p.lineTo( a.x(), a.y() ) ;
        }
        p.closePath() ;
        g.setColor( c ) ;
        g.fill( p ) ;
    }
}
