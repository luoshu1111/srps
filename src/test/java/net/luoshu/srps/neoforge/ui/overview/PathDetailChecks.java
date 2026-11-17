package net.luoshu.srps.neoforge.ui.overview;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.client.ui.PathTransitionChecks;

public final class PathDetailChecks {
    public static void main(String[] args) {run();}
    public static void run() {
        PathTransitionChecks.run();
        var state=PathSelection.EMPTY.unlock(SrpsPaths.TRAILBLAZE).unlock(SrpsPaths.ABUNDANCE).select(SrpsPaths.TRAILBLAZE);
        var guard=new PathDetailActions.Confirmation();
        require(!guard.confirm(state),"confirmation_requires_a_pending_choice");
        guard.previous=SrpsPaths.TRAILBLAZE;
        require(!guard.confirm(state.select(SrpsPaths.ABUNDANCE)),"changed_primary_invalidates_confirmation");
        require(!guard.confirm(state),"stale_confirmation_is_consumed");
        guard.previous=SrpsPaths.TRAILBLAZE;
        require(guard.confirm(state) && !guard.confirm(state),"confirmation_is_single_use");
        guard.emptyPrimary=true;
        require(guard.confirm(PathSelection.EMPTY) && !guard.confirm(PathSelection.EMPTY),"empty_primary_confirmation_is_single_use");
        guard.emptyPrimary=true;
        require(!guard.confirm(state),"new_primary_invalidates_empty_confirmation");
        require(!guard.finishHold(4_000_000_000L),"finish_without_press_is_rejected");
        guard.startHold(1);
        require(!guard.finishHold(3_000_000_000L),"less_than_three_seconds_is_rejected");
        guard.startHold(1);
        guard.cancelHold();
        require(!guard.finishHold(4_000_000_000L),"leaving_the_button_cancels_the_hold");
        guard.startHold(1);
        guard.startHold(2_000_000_000L);
        require(guard.finishHold(3_000_000_001L),"three_seconds_completes_once");
        require(!guard.finishHold(6_000_000_001L),"hold_completion_cannot_be_replayed");
        require(PathUiSupport.points(15.5095403634011).equals("15.5"),"point_display_removes_floating_point_tail");
        require(PathUiSupport.points(99.999).equals("99.99"),"display_never_implies_unowned_spendable_points");
    }
    private static void require(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
