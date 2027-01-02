package com.sandy.arttutor.image;

import javax.imageio.ImageIO ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.image.BufferedImage ;
import java.awt.image.DataBufferInt ;
import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;

/** Reading, writing and scaling pictures. */
public final class Pictures {

    private Pictures() {}

    /** The picture as RGB pixels, ready for fast drawing. */
    public static BufferedImage read( File f ) throws IOException {
        if( !f.isFile() ) throw new IOException( f.getName() + " is missing" ) ;
        BufferedImage i = ImageIO.read( f ) ;
        if( i == null ) throw new IOException( f.getName() + " is not a picture that can be read" ) ;
        return rgb( i ) ;
    }

    public static BufferedImage rgb( BufferedImage i ) {
        if( i.getType() == BufferedImage.TYPE_INT_RGB ) return i ;
        BufferedImage r = new BufferedImage( i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = r.createGraphics() ;
        g.drawImage( i, 0, 0, null ) ;
        g.dispose() ;
        return r ;
    }

    public static void writePng( BufferedImage i, File f ) throws IOException {
        File dir = f.getAbsoluteFile().getParentFile() ;
        Files.createDirectories( dir.toPath() ) ;
        File tmp = File.createTempFile( ".picture-", ".png", dir ) ;
        try {
            if( !ImageIO.write( i, "png", tmp ) ) throw new IOException( "Could not write " + f.getName() ) ;
            Files.move( tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }

    /** Scaled down to this width, halving at a time so that fine detail doesn't break up; never scaled up. */
    public static BufferedImage toWidth( BufferedImage i, int width ) {
        if( width <= 0 || i.getWidth() <= width ) return i ;
        while( i.getWidth() >= width * 2 ) i = draw( i, i.getWidth() / 2, Math.max( 1, i.getHeight() / 2 ) ) ;
        return i.getWidth() == width ? i : draw( i, width, Math.max( 1, Math.round( (float) i.getHeight() * width / i.getWidth() ) ) ) ;
    }

    /** Scaled to exactly this size, as {@link #toWidth} does it. */
    public static BufferedImage toSize( BufferedImage i, int w, int h ) {
        i = toWidth( rgb( i ), w ) ;
        return i.getWidth() == w && i.getHeight() == h ? i : draw( i, w, h ) ;
    }

    private static BufferedImage draw( BufferedImage i, int w, int h ) {
        BufferedImage r = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = r.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        g.drawImage( i, 0, 0, w, h, null ) ;
        g.dispose() ;
        return r ;
    }

    static int[] pixels( BufferedImage rgb ) {
        return ( (DataBufferInt) rgb.getRaster().getDataBuffer() ).getData() ;
    }
}
