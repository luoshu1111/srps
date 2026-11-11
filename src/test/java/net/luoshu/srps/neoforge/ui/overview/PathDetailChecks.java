package net.luoshu.srps.neoforge.ui.overview;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;

// 验证切换确认不可重放、过期主命途被拒绝以及长按取消和三秒边界。
public final class PathDetailChecks {
    public static void run() {
        net.luoshu.srps.neoforge.client.ui.PathTransitionChecks.run();
        var state=PathSelection.EMPTY.unlock(SrpsPaths.TRAILBLAZE).unlock(SrpsPaths.ABUNDANCE).select(SrpsPaths.TRAILBLAZE);
        var guard=new PathDetailActions.Confirmation();
        require(!guard.confirm(state),"confirmation requires a pending choice");
        guard.previous=SrpsPaths.TRAILBLAZE;
        require(!guard.confirm(state.select(SrpsPaths.ABUNDANCE)),"changed primary invalidates confirmation");
        require(!guard.confirm(state),"stale confirmation is consumed");
        guard.previous=SrpsPaths.TRAILBLAZE;
        require(guard.confirm(state) && !guard.confirm(state),"confirmation is single-use");
        require(!guard.finishHold(4_000_000_000L),"finish without press is rejected");
        guard.startHold(1);
        require(!guard.finishHold(3_000_000_000L),"less than three seconds is rejected");
        guard.startHold(1);
        guard.cancelHold();
        require(!guard.finishHold(4_000_000_000L),"leaving the button cancels the hold");
        guard.startHold(1);
        guard.startHold(2_000_000_000L);
        require(guard.finishHold(3_000_000_001L),"three seconds completes once");
        require(!guard.finishHold(6_000_000_001L),"hold completion cannot be replayed");
        require(PathUiSupport.points(15.5095403634011).equals("15.5"),"point display removes floating point tail");
        require(PathUiSupport.points(99.999).equals("99.99"),"display never implies unowned spendable points");
    }
    private static void require(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
