package ai.automatio.netbeans;

import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;

/** Puts the cursor in a field once its dialog is on the screen. */
final class FocusWhenShown implements AncestorListener {
    @Override
    public void ancestorAdded(AncestorEvent event) {
        event.getComponent().requestFocusInWindow();
    }

    @Override
    public void ancestorRemoved(AncestorEvent event) {}

    @Override
    public void ancestorMoved(AncestorEvent event) {}
}
