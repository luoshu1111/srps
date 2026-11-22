package net.luoshu.srps.neoforge.client.ui;

public final class PathTransitionChecks {
    public static void run() {
        checkOpenSound(UiSounds.Page.OUTSIDE, UiSounds.Page.OVERVIEW, UiSounds.Page.DOSSIER, UiSounds.Page.OTHER);
        checkOpenSound(UiSounds.Page.OVERVIEW, UiSounds.Page.DOSSIER);
        checkOpenSound(UiSounds.Page.DOSSIER, UiSounds.Page.OVERVIEW);
        checkOpenSound(UiSounds.Page.OTHER, UiSounds.Page.OVERVIEW);
        for(float x:new float[]{-40,120,320,600})for(float y:new float[]{-30,80,240,500}) {
            float radius=PathPageTransition.radius(x,y,120,80,520,340);
            for(float cornerX:new float[]{120,520})for(float cornerY:new float[]{80,340})
                if(radius<Math.hypot(x-cornerX,y-cornerY))throw new AssertionError("circular_reveal_must_reach_every_canvas_corner");
        }
        for(float scale:new float[]{.75f,1,1.6f})for(int position=0;position<12;position++) {
            double angle=position*Math.PI/6;
            var star=new PathConstellationTransition.Bounds((240+(float)Math.cos(angle)*140)*scale,(150+(float)Math.sin(angle)*90)*scale,21*scale,21*scale);
            var portrait=new PathConstellationTransition.Bounds(62*scale,64*scale,39*scale,39*scale);
            var first=PathConstellationTransition.align(star,portrait,0);
            close(first.scale(),1);close(first.x(),0);close(first.y(),0);
            var last=PathConstellationTransition.align(star,portrait,1);
            close(star.x()*last.scale()+last.x(),portrait.x());
            close(star.y()*last.scale()+last.y(),portrait.y());
            close(star.width()*last.scale(),portrait.width());
            float previousZoom=-1,previousAlpha=-1;
            for(int frame=0;frame<=100;frame++) {
                float progress=frame/100f;
                var forward=PathConstellationTransition.motion(progress,false);
                var reverse=PathConstellationTransition.motion(1-progress,true);
                close(forward.zoom(),reverse.zoom());close(forward.detailAlpha(),reverse.detailAlpha());
                close(forward.starAlpha()+forward.detailAlpha(),1);
                close(forward.starTextAlpha(),reverse.starTextAlpha());close(forward.detailTextAlpha(),reverse.detailTextAlpha());
                if(forward.starTextAlpha()<0 || forward.starTextAlpha()>forward.starAlpha()+.001f
                    || forward.detailTextAlpha()<0 || forward.detailTextAlpha()>forward.detailAlpha()+.001f)
                    throw new AssertionError("text_opacity_must_fit_inside_the_page_opacity");
                if(forward.zoom()<previousZoom || forward.detailAlpha()<previousAlpha)throw new AssertionError("transition_must_not_reverse_mid_flight");
                previousZoom=forward.zoom();previousAlpha=forward.detailAlpha();
            }
        }
        var start=PathConstellationTransition.motion(0,false);close(start.zoom(),0);close(start.detailAlpha(),0);
        var end=PathConstellationTransition.motion(1,false);close(end.zoom(),1);close(end.detailAlpha(),1);
        var boundary=PathConstellationTransition.motion(3f/7,false);close(boundary.detailAlpha(),0);
        close(PathConstellationTransition.motion(.5f,false).zoom(),.5f);
        var fade=PathConstellationTransition.motion(5f/7,false);
        close(fade.starAlpha(),.5f);close(fade.detailAlpha(),.5f);
        if(fade.zoom()<=boundary.zoom() || fade.zoom()>=1)throw new AssertionError("zoom_must_continue_during_the_crossfade");
        var fadeBack=PathConstellationTransition.motion(2f/7,true);
        close(fadeBack.starAlpha(),.5f);close(fadeBack.detailAlpha(),.5f);
        close(fadeBack.zoom(),fade.zoom());
        close(PathConstellationTransition.motion(.05f/.5f,false).starTextAlpha(),.5f);
        close(PathConstellationTransition.motion(.1f/.5f,false).starTextAlpha(),0);
        close(PathConstellationTransition.motion(.05f/.5f,true).detailTextAlpha(),.5f);
        close(PathConstellationTransition.motion(.1f/.5f,true).detailTextAlpha(),0);
        close(fade.starTextAlpha(),0);close(fade.detailTextAlpha(),0);
        close(PathConstellationTransition.motion(1-.1f/.5f,false).detailTextAlpha(),0);
        close(PathConstellationTransition.motion(1-.05f/.5f,false).detailTextAlpha(),.5f);
        close(start.starTextAlpha(),1);close(end.detailTextAlpha(),1);
    }
    private static void checkOpenSound(UiSounds.Page from, UiSounds.Page... audible) {
        var expected = java.util.List.of(audible);
        for (var to : UiSounds.Page.values()) {
            if (to.playsOpenFrom(from) != expected.contains(to)) throw new AssertionError(from + " -> " + to);
        }
    }
    private static void close(float actual,float expected) {
        if(Math.abs(actual-expected)>.001f)throw new AssertionError(actual+" != "+expected);
    }
}
