package com.sandy.arttutor.io;

import com.sandy.arttutor.core.Tutorial ;

import java.io.File ;
import java.io.IOException ;
import java.text.Normalizer ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Locale ;

/**
 * A folder of painting work. Its {@code tutorials} subfolder holds one
 * folder per tutorial; other subfolders are left alone, so the user's own
 * practice can sit beside it.
 */
public record Workspace( File root ) {

    public static final String TUTORIALS = "tutorials" ;

    public enum State { READY, UNFINISHED, BROKEN }

    /**
     * One tutorial's folder.
     *
     * @param tutorial its contents; null unless READY
     * @param title    its title, or the folder's name if that can't be read
     * @param problem  why it can't be read; null unless BROKEN
     */
    public record Entry( File folder, State state, String title, Tutorial tutorial, String problem ) {

        public File file( Tutorial.Picture p ) {
            return new File( folder, p.image() ) ;
        }
    }

    public File tutorialsDir() {
        return new File( root, TUTORIALS ) ;
    }

    /** Every tutorial, finished or not, by title. Folders that hold neither are skipped. */
    public List<Entry> list() {
        List<Entry> l = new ArrayList<>() ;
        File[] dirs = tutorialsDir().listFiles( f -> f.isDirectory() && !f.isHidden() ) ;
        if( dirs != null ) for( File d : dirs ) {
            Entry e = entry( d ) ;
            if( e != null ) l.add( e ) ;
        }
        l.sort( Comparator.comparing( Entry::title, String.CASE_INSENSITIVE_ORDER ) ) ;
        return l ;
    }

    /** What one folder holds; null if it isn't a tutorial's. */
    public static Entry entry( File folder ) {
        if( TutorialFile.in( folder ).isFile() ) {
            try {
                Tutorial t = TutorialFile.read( folder ) ;
                return new Entry( folder, State.READY, t.title(), t, null ) ;
            }
            catch( IOException e ) {
                return new Entry( folder, State.BROKEN, folder.getName(), null, e.getMessage() ) ;
            }
        }
        if( DraftFile.in( folder ).isFile() ) {
            try {
                return new Entry( folder, State.UNFINISHED, DraftFile.read( folder ).title(), null, null ) ;
            }
            catch( IOException e ) {
                return new Entry( folder, State.BROKEN, folder.getName(), null, e.getMessage() ) ;
            }
        }
        return null ;
    }

    /** A short folder name made from a title: "Lighthouse in a Stormy Sea!" gives lighthouse-in-a-stormy-sea. */
    public static String slug( String title ) {
        String s = Normalizer.normalize( title, Normalizer.Form.NFD ).replaceAll( "\\p{M}", "" )
                             .toLowerCase( Locale.ROOT ).replaceAll( "[^a-z0-9]+", "-" ).replaceAll( "^-|-$", "" ) ;
        if( s.length() > 48 ) {
            int cut = s.lastIndexOf( '-', 48 ) ;
            s = s.substring( 0, cut > 20 ? cut : 48 ) ;
        }
        return s ;
    }
}
