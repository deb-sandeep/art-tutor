package com.sandy.arttutor.ui;

import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;

import javax.swing.Timer ;

/** Moves to the next stage while the model is playing. Any move or change of speed starts the wait afresh. */
final class Player {

    private final Timer timer ;

    Player( TutorModel model ) {
        timer = new Timer( 1000, e -> model.next() ) ;
        timer.setRepeats( false ) ;
        model.addListener( e -> {
            if( !( e instanceof TutorEvent.PictureChanged || e instanceof TutorEvent.PlaybackChanged ) ) return ;
            timer.stop() ;
            if( !model.isPlaying() ) return ;
            timer.setInitialDelay( (int) ( model.getSecondsPerPicture() * 1000 ) ) ;
            timer.restart() ;
        } ) ;
    }
}
