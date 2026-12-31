package com.sandy.arttutor;

import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.TutorFrame ;
import com.sandy.arttutor.ui.theme.ThemeManager ;

import javax.swing.SwingUtilities ;
import java.awt.Desktop ;
import java.io.File ;

/**
 * Entry point for Art Tutor. The optional argument is a folder to open: a
 * workspace, or one tutorial. Without it the last ones are opened again.
 */
public class ArtTutorMain {

    public static void main( String[] args ) {
        System.setProperty( "apple.awt.application.name", TutorFrame.APP_NAME ) ;
        File folder = args.length > 0 ? new File( args[0] ).getAbsoluteFile().toPath().normalize().toFile() : null ;
        SwingUtilities.invokeLater( () -> start( folder ) ) ;
    }

    private static void start( File folder ) {
        ThemeManager themes = new ThemeManager() ;
        themes.install() ;
        TutorFrame frame = new TutorFrame( new TutorModel(), themes ) ;
        if( Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported( Desktop.Action.APP_QUIT_HANDLER ) ) {
            Desktop.getDesktop().setQuitHandler( ( e, response ) -> {
                response.cancelQuit() ;
                frame.requestExit() ;
            } ) ;
        }
        frame.showWindow() ;
        SwingUtilities.invokeLater( () -> frame.openAtStart( folder ) ) ;
    }
}
