package com.sandy.arttutor.ui.common;

import javax.swing.JOptionPane ;
import java.awt.Component ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.List ;

/** Shows pictures in the Finder, in their folder and selected. */
public final class Finder {

    public static final String LABEL = "Show in Finder" ;

    private Finder() {}

    /** @param over for a message if they can't be shown */
    public static void show( Component over, List<File> files ) {
        List<File> there = files.stream().filter( File::isFile ).toList() ;
        if( there.isEmpty() ) {
            tell( over, files.size() == 1 ? "The picture isn't there any more:\n" + files.get( 0 ) : "The pictures aren't there any more." ) ;
            return ;
        }
        try {
            new ProcessBuilder( command( there ) ).redirectErrorStream( true ).redirectOutput( ProcessBuilder.Redirect.DISCARD ).start() ;
        }
        catch( IOException e ) {
            tell( over, "Could not open the Finder: " + e.getMessage() ) ;
        }
    }

    static List<String> command( List<File> files ) {
        List<String> l = new ArrayList<>( List.of( "/usr/bin/open", "-R" ) ) ;
        for( File f : files ) l.add( f.getAbsolutePath() ) ;
        return l ;
    }

    private static void tell( Component over, String s ) {
        JOptionPane.showMessageDialog( over, s, LABEL, JOptionPane.WARNING_MESSAGE ) ;
    }
}
