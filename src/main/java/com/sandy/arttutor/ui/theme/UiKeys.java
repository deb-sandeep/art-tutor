package com.sandy.arttutor.ui.theme;

import javax.swing.UIManager ;
import java.awt.Color ;

/**
 * Names of the custom UIManager colours used by our own drawing. Values per
 * theme live in FlatLightLaf.properties and FlatDarkLaf.properties in this
 * package's resources. Read them while painting, never cache them.
 */
public final class UiKeys {

    /** Behind pictures: a neutral grey in both themes, so that it doesn't tint how colours are seen. */
    public static final String EASEL        = "Tutor.easel" ;
    public static final String EASEL_TEXT   = "Tutor.easelText" ;
    /** Outline of the picture on display and of kept frames. */
    public static final String CHOSEN       = "Tutor.chosen" ;
    public static final String CHOSEN_TEXT  = "Tutor.chosenText" ;
    /** Outline of the frame the video has reached. */
    public static final String REACHED      = "Tutor.reached" ;
    public static final String HOVER        = "Tutor.hover" ;
    public static final String WARNING      = "Tutor.warning" ;
    public static final String CROP_LINE    = "Tutor.cropLine" ;

    private UiKeys() {}

    /** The colour for a key in the current theme; magenta if the key is missing, so gaps are obvious. */
    public static Color color( String key ) {
        Color c = UIManager.getColor( key ) ;
        return c != null ? c : Color.MAGENTA ;
    }
}
