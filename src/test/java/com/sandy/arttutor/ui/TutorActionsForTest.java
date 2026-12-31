package com.sandy.arttutor.ui;

import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.display.DisplayPanel ;
import com.sandy.arttutor.ui.theme.ThemeManager ;

import java.lang.reflect.Proxy ;

/** A display panel by itself, whose commands to the window go nowhere. */
public final class TutorActionsForTest {

    private TutorActionsForTest() {}

    public static DisplayPanel displayPanel( TutorModel model ) {
        ThemeManager themes = new ThemeManager() ;
        themes.install() ;
        TutorActions.Host nowhere = (TutorActions.Host) Proxy.newProxyInstance( TutorActionsForTest.class.getClassLoader(),
                new Class<?>[]{ TutorActions.Host.class }, ( p, m, a ) -> null ) ;
        return new DisplayPanel( model, new TutorActions( model, themes, nowhere ), new ImageStore( 0, 4 ) ) ;
    }
}
