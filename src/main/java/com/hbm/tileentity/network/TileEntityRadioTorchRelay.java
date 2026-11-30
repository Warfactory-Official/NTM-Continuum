package com.hbm.tileentity.network;

import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.RadioRelayMenu;
import com.hbm.module.Calculator;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.network.RTTYSystem.RTTYChannel;
import com.mojang.serialization.Codec;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.7 {@code TileEntityRadioTorchRelay}, the calculation relay: every {@code $name$} in the expression is the last
 * signal on channel {@code name}, and whenever one of them changes the result is broadcast on the relay's channel.
 */
public class TileEntityRadioTorchRelay extends TileEntityLoadedBase
        implements IControlReceiver, MenuProvider, RadioTorchTicking {

    private static final Codec<Map<String, String>> VARIABLES_CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING);

    /** 1.7 never clears this, so once set the relay recalculates and broadcasts every tick until reloaded. */
    public boolean forceUpdate = false;
    public boolean polling = false;
    public String channel = "";
    public String expression = "";
    /** Channel name to the signal last read from it, "" before the first. */
    public Map<String, String> variables = new LinkedHashMap<>();
    public double lastState = 0D;

    public TileEntityRadioTorchRelay(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADIO_TORCH_RELAY.get(), pos, state);
    }

    @Override
    public void serverTick() {
        if (level == null) return;

        if (!this.expression.isEmpty() && !this.channel.isEmpty()) {
            boolean sendUpdate = false;

            for (Map.Entry<String, String> freq : variables.entrySet()) {
                RTTYChannel chan = RTTYSystem.listen(level, freq.getKey());
                if (chan == null) continue;

                String rec = "" + chan.signal;

                if (this.polling || this.forceUpdate || !rec.equals(freq.getValue())) {
                    if (this.polling && chan.timeStamp < level.getGameTime() - 1) rec = "0";
                    freq.setValue(rec);
                    sendUpdate = true;
                }
            }

            // if at least once value has changed, either through polling or actual state change, caluculate and send the result
            if (sendUpdate) {
                try {
                    this.lastState = Calculator.evaluateExpression(this.generateExpression());
                    RTTYSystem.broadcast(level, channel, "" + this.lastState);
                } catch (RuntimeException ex) {
                    // port: 1.7 lets a malformed expression or a non-numeric signal crash the server tick
                }
            }
        }

        networkPackNT();
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        super.serialize(buf);
        buf.writeBoolean(polling);
        buf.writeUtf(channel);
        buf.writeUtf(expression);
        buf.writeDouble(lastState);
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        super.deserialize(buf);
        this.polling = buf.readBoolean();
        this.channel = buf.readUtf();
        this.expression = buf.readUtf();
        this.lastState = buf.readDouble();
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        this.polling = input.getBooleanOr("p", false);
        this.channel = input.getStringOr("c", "");
        this.expression = input.getStringOr("e", "");
        this.lastState = input.getDoubleOr("l", 0D);
        this.variables = new LinkedHashMap<>(input.read("v", VARIABLES_CODEC).orElse(Map.of()));
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putBoolean("p", polling);
        output.putString("c", channel);
        output.putString("e", expression);
        output.putDouble("l", lastState);
        output.store("v", VARIABLES_CODEC, variables);
    }

    public void setChannel(String channel) {
        if (this.channel.equals(channel)) return;

        this.channel = channel;
        this.forceUpdate = true;
    }

    public void setExpression(String expression) {
        if (this.expression.equals(expression)) return;

        this.expression = expression;
        this.forceUpdate = true;

        this.variables = new LinkedHashMap<>();

        List<String> vars = getVariablesFromExpression();
        for (String var : vars) this.variables.put(var, "");
    }

    @Override
    public boolean hasPermission(Player player) {
        return player.distanceToSqr(worldPosition.getCenter()) < 16D * 16D;
    }

    @Override
    public void receiveControl(CompoundTag data) {
        if (data.contains("p")) this.polling = Tags.getBooleanOr(data, "p", polling);
        if (data.contains("e")) this.setExpression(limit(Tags.getStringOr(data, "e", ""), 100));
        if (data.contains("c")) this.setChannel(limit(Tags.getStringOr(data, "c", ""), RTTYSystem.MAX_CHAN_LENGTH));

        this.setChanged();
        this.dataChanged();
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** Substitutes all varnames with the actual variable values */
    public String generateExpression() {
        if (!expression.contains("$")) return expression;

        StringBuilder joined = new StringBuilder();
        StringBuilder var = new StringBuilder();
        boolean readingVar = false;

        for (char c : expression.toCharArray()) {

            if (c == '$') {
                if (!readingVar) {
                    readingVar = true;
                } else {
                    String variable = variables.getOrDefault(var.toString(), "");
                    if (variable.isEmpty()) variable = "0";
                    joined.append(variable);
                    var.delete(0, var.length());
                    readingVar = false;
                }
            } else {
                if (readingVar) {
                    var.append(c);
                } else {
                    joined.append(c);
                }
            }
        }

        return joined.toString();
    }

    /** Extracts all the variable names from the current expression */
    public List<String> getVariablesFromExpression() {
        List<String> vars = new ArrayList<>();
        if (!expression.contains("$")) return vars;

        StringBuilder var = new StringBuilder();
        boolean readingVar = false;

        for (char c : expression.toCharArray()) {

            if (c == '$') {
                if (!readingVar) {
                    readingVar = true;
                } else {
                    vars.add(var.toString());
                    var.delete(0, var.length());
                    readingVar = false;
                }
            } else if (readingVar) {
                var.append(c);
            }
        }

        return vars;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.rttyRelay");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RadioRelayMenu(id, inventory, this);
    }
}
