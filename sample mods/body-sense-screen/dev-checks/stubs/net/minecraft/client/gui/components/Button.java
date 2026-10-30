package net.minecraft.client.gui.components;

import net.minecraft.network.chat.Component;

public class Button {
    public boolean active = true;
    private Component message;

    public interface OnPress {
        void onPress(Button button);
    }

    public static class Builder {
        private final Component message;

        Builder(Component message, OnPress press) {
            this.message = message;
        }

        public Builder bounds(int x, int y, int w, int h) {
            return this;
        }

        public Button build() {
            Button b = new Button();
            b.message = message;
            return b;
        }
    }

    public static Builder builder(Component message, OnPress press) {
        return new Builder(message, press);
    }

    public void setMessage(Component message) {
        this.message = message;
    }
}
