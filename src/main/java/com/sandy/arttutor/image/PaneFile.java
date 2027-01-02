package com.sandy.arttutor.image;

import java.io.BufferedInputStream ;
import java.io.BufferedOutputStream ;
import java.io.DataInputStream ;
import java.io.DataOutputStream ;
import java.io.File ;
import java.io.IOException ;
import java.nio.ByteBuffer ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.zip.Deflater ;
import java.util.zip.DeflaterOutputStream ;
import java.util.zip.InflaterInputStream ;

/**
 * Glass panes kept on disk, as working one out takes much longer than reading
 * it. They can be deleted at any time: they are made again when needed.
 */
public final class PaneFile {

    private static final int MAGIC = 0x50414E45, VERSION = 1 ;      // another version for another way of making them

    private PaneFile() {}

    /** Says which pictures, as they are now, a pane was made of. */
    public static String stamp( File from, File to, int width, int height ) {
        return from.getName() + "|" + from.length() + "|" + from.lastModified() + "|" + to.getName() + "|" + to.length() + "|" + to.lastModified()
               + "|" + width + "x" + height ;
    }

    /** @return null if there is none, or it was made of other pictures, or can't be read */
    public static GlassPane read( File f, String stamp ) {
        if( !f.isFile() ) return null ;
        try( DataInputStream in = new DataInputStream( new BufferedInputStream( Files.newInputStream( f.toPath() ), 1 << 16 ) ) ) {
            if( in.readInt() != MAGIC || in.readInt() != VERSION || !in.readUTF().equals( stamp ) ) return null ;
            int w = in.readInt(), h = in.readInt(), colour = in.readInt() ;
            double cover = in.readDouble() ;
            boolean opaque = in.readBoolean() ;
            if( w < 1 || h < 1 || (long) w * h > 20_000_000 ) return null ;
            try( InflaterInputStream z = new InflaterInputStream( in, new java.util.zip.Inflater(), 1 << 16 ) ) {
                int[] through = dots( z, w * h ) ;
                return GlassPane.of( w, h, through, opaque ? dots( z, w * h ) : null, colour, cover ) ;
            }
        }
        catch( IOException e ) {
            return null ;
        }
    }

    public static void write( File f, String stamp, GlassPane p ) throws IOException {
        Files.createDirectories( f.getParentFile().toPath() ) ;
        File part = File.createTempFile( "pane", ".part", f.getParentFile() ) ;
        try {
            Deflater fast = new Deflater( Deflater.BEST_SPEED ) ;
            try( DataOutputStream out = new DataOutputStream( new BufferedOutputStream( Files.newOutputStream( part.toPath() ), 1 << 16 ) ) ) {
                out.writeInt( MAGIC ) ;
                out.writeInt( VERSION ) ;
                out.writeUTF( stamp ) ;
                out.writeInt( p.getWidth() ) ;
                out.writeInt( p.getHeight() ) ;
                out.writeInt( p.getColour() ) ;
                out.writeDouble( p.getCover() ) ;
                out.writeBoolean( p.getOpaque() != null ) ;
                try( DeflaterOutputStream z = new DeflaterOutputStream( out, fast, 1 << 16 ) ) {
                    z.write( bytes( p.getThrough() ) ) ;
                    if( p.getOpaque() != null ) z.write( bytes( p.getOpaque() ) ) ;
                }
            }
            finally {
                fast.end() ;
            }
            Files.move( part.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING ) ;
        }
        finally {
            Files.deleteIfExists( part.toPath() ) ;
        }
    }

    private static byte[] bytes( int[] dots ) {
        ByteBuffer b = ByteBuffer.allocate( dots.length * 4 ) ;
        b.asIntBuffer().put( dots ) ;
        return b.array() ;
    }

    private static int[] dots( InflaterInputStream z, int n ) throws IOException {
        byte[] b = z.readNBytes( n * 4 ) ;
        if( b.length < n * 4 ) throw new IOException( "too short" ) ;
        int[] d = new int[n] ;
        ByteBuffer.wrap( b ).asIntBuffer().get( d ) ;
        return d ;
    }
}
