/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.core.Identifier;
import com.viaversion.viaversion.libs.mcstructs.dialog.ActionButton;
import com.viaversion.viaversion.libs.mcstructs.dialog.AfterAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.Dialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.Input;
import com.viaversion.viaversion.libs.mcstructs.dialog.action.CustomAllAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.MultiActionDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.NoticeDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.BooleanInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.NumberRangeInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.SingleOptionInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.TextInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import java.util.ArrayList;
import java.util.Locale;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.DataDrivenScreenClosedReason;
import net.raphimc.viabedrock.protocol.model.DataStoreAction;
import net.raphimc.viabedrock.protocol.storage.DataDrivenUiStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/**
 * Data-driven UI (DDUI) screens and their data stores. A server shows a screen by identifier, and the client resolves
 * that identifier to a {@code ddui/root} definition from its packs. The definition binds controls to data store paths.
 * The Java presentation reuses the dialog path of server forms; the screen stays open after an action button.
 */
public final class DataDrivenUiPackets {

    public static final String RESPONSE_PREFIX = "viabedrock:ddui/";

    private DataDrivenUiPackets() {
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.DATA_STORE, null, DataDrivenUiPackets::handleDataStore);
        protocol.registerClientbound(ClientboundBedrockPackets.DATA_DRIVEN_UI_SHOW_SCREEN, null, DataDrivenUiPackets::handleShowScreen);
        protocol.registerClientbound(ClientboundBedrockPackets.DATA_DRIVEN_UI_CLOSE_SCREEN, null, DataDrivenUiPackets::handleCloseScreen);
        protocol.registerClientbound(ClientboundBedrockPackets.DATA_DRIVEN_UI_RELOAD, null, wrapper -> {
            wrapper.cancel();
            wrapper.user().get(ResourcePackStorage.class).reloadDataDrivenScreenUi();
            present(wrapper.user(), true);
        });
    }

    static void handleDataStore(final PacketWrapper wrapper) {
        wrapper.cancel();
        final DataDrivenUiStorage storage = wrapper.user().get(DataDrivenUiStorage.class);
        for (final DataStoreAction action : wrapper.read(BedrockTypes.DATA_STORE_ACTION_ARRAY)) {
            storage.apply(action);
        }
        present(wrapper.user(), false);
    }

    static void handleShowScreen(final PacketWrapper wrapper) {
        wrapper.cancel();
        final String screenId = wrapper.read(BedrockTypes.STRING);
        final long formId = wrapper.read(BedrockTypes.UNSIGNED_INT_LE);
        final Long instanceId = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.UNSIGNED_INT_LE) : null;
        final UserConnection user = wrapper.user();
        final InventoryTracker inventory = user.get(InventoryTracker.class);
        // A native client refuses a second screen while one is open and reports the new form as busy.
        if (inventory.isNonInventoryScreenOpen()) {
            sendClosed(user, formId, DataDrivenScreenClosedReason.UserBusy);
            return;
        }
        if (!user.get(ResourcePackStorage.class).getDataDrivenScreenUi().defines(screenId)) {
            sendClosed(user, formId, DataDrivenScreenClosedReason.InvalidForm);
            return;
        }
        inventory.closeContainerForForm();
        user.get(DataDrivenUiStorage.class).open(screenId, formId, instanceId);
        present(user, true);
    }

    static void handleCloseScreen(final PacketWrapper wrapper) {
        wrapper.cancel();
        final Long formId = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.UNSIGNED_INT_LE) : null;
        final DataDrivenUiStorage storage = wrapper.user().get(DataDrivenUiStorage.class);
        final DataDrivenUiStorage.Screen screen = storage.screen();
        if (screen == null || formId != null && formId != screen.formId()) {
            return;
        }
        close(wrapper.user(), formId == null ? DataDrivenScreenClosedReason.ProgrammaticCloseAll
                : DataDrivenScreenClosedReason.ProgrammaticClose);
    }

    /** Handles a Java dialog action for the open screen. Returns false for other dialogs. */
    public static boolean handleResponse(final PacketWrapper wrapper, final String id, final CompoundTag payload) {
        if (!id.startsWith(RESPONSE_PREFIX)) {
            return false;
        }
        wrapper.cancel();
        final UserConnection user = wrapper.user();
        final DataDrivenUiStorage storage = user.get(DataDrivenUiStorage.class);
        final DataDrivenUiStorage.Screen screen = storage.screen();
        if (payload == null || screen == null || screen.presented() == null || !id.equals(screen.responseIdentifier())) {
            return true;
        }
        final var elements = screen.presented().elements();
        for (int index = 0; index < elements.size(); index++) {
            final String key = "e" + index;
            if (!payload.contains(key)) {
                continue;
            }
            switch (elements.get(index)) {
                case DataDrivenScreenUi.Toggle toggle when toggle.binding() != null -> {
                    final boolean value = payload.getBoolean(key);
                    if (value != toggle.value()) {
                        set(user, toggle.binding(), value);
                    }
                }
                case DataDrivenScreenUi.Slider slider when slider.binding() != null
                        && payload.get(key) instanceof NumberTag number -> {
                    final double value = number.asDouble();
                    if (value != slider.value()) {
                        set(user, slider.binding(), value);
                    }
                }
                case DataDrivenScreenUi.Dropdown dropdown when dropdown.binding() != null -> {
                    final int option = parseIndex(payload.getString(key, ""));
                    if (option >= 0 && option < dropdown.options().size()
                            && dropdown.options().get(option).value() != dropdown.value()) {
                        set(user, dropdown.binding(), dropdown.options().get(option).value());
                    }
                }
                case DataDrivenScreenUi.TextField field when field.binding() != null -> {
                    final String value = payload.getString(key, field.value());
                    if (!value.equals(field.value())) {
                        set(user, field.binding(), value);
                    }
                }
                default -> {
                }
            }
        }
        if (payload.getBoolean("exit", false)) {
            close(user, DataDrivenScreenClosedReason.ClientCanceled);
            return true;
        }
        final int pressed = payload.getInt("element", -1);
        if (pressed >= 0 && pressed < elements.size() && elements.get(pressed) instanceof DataDrivenScreenUi.Button button
                && button.action() != null && !button.disabled()) {
            // Native dataStoreButtonPress adds 1.0 to the action's number. A close action then sends its pending
            // updates and closes the screen.
            final Object current = storage.get(button.action().dataStore(), button.action().property(), button.action().path());
            set(user, button.action(), (current instanceof Number number ? number.doubleValue() : 0D) + 1D);
            if (button.closes()) {
                close(user, DataDrivenScreenClosedReason.ClientCanceled);
                return true;
            }
        }
        present(user, true);
        return true;
    }

    private static int parseIndex(final String value) {
        try {
            return Integer.parseInt(value);
        } catch (final NumberFormatException invalid) {
            return -1;
        }
    }

    private static void set(final UserConnection user, final DataDrivenScreenUi.Binding binding, final Object value) {
        final DataStoreAction.Update update = user.get(DataDrivenUiStorage.class)
                .set(binding.dataStore(), binding.property(), binding.path(), value);
        if (update != null) {
            final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.DATA_STORE, user);
            packet.write(BedrockTypes.DATA_STORE_UPDATE, update);
            packet.sendToServer(BedrockProtocol.class);
        }
    }

    private static void close(final UserConnection user, final DataDrivenScreenClosedReason reason) {
        final DataDrivenUiStorage.Screen screen = user.get(DataDrivenUiStorage.class).close();
        if (screen == null) {
            return;
        }
        PacketWrapper.create(ClientboundPackets26_3.CLEAR_DIALOG, user).send(BedrockProtocol.class);
        sendClosed(user, screen.formId(), reason);
    }

    /** Cereal writes this enum by its lower-case name, not its numeric value. */
    static void sendClosed(final UserConnection user, final long formId, final DataDrivenScreenClosedReason reason) {
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.DATA_DRIVEN_SCREEN_CLOSED, user);
        packet.write(BedrockTypes.UNSIGNED_INT_LE, formId);
        packet.write(BedrockTypes.STRING, reason.name().toLowerCase(Locale.ROOT));
        packet.sendToServer(BedrockProtocol.class);
    }

    /** Shows the open screen again. Without force, only a changed presentation replaces the dialog. */
    static void present(final UserConnection user, final boolean force) {
        final DataDrivenUiStorage storage = user.get(DataDrivenUiStorage.class);
        final DataDrivenUiStorage.Screen screen = storage.screen();
        if (screen == null || !force && screen.presented() == null) {
            return;
        }
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        final DataDrivenScreenUi.Form form = resources.getDataDrivenScreenUi().resolve(screen.screenId(), screen.dataInstanceId(),
                storage::get, text -> text.startsWith("{") && text.contains("\"rawtext\"")
                        ? TextUtil.resolveRawText(text, resources.getTexts()::translate) : text);
        if (form == null) {
            close(user, DataDrivenScreenClosedReason.InvalidForm);
            return;
        }
        if (!force && form.equals(screen.presented())) {
            return;
        }
        screen.present(form);
        final Dialog dialog = dialog(user, screen.responseIdentifier(), form, resources.getTexts().get("gui.close"));
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.SHOW_DIALOG, user);
        packet.write(Types.TRUSTED_COMPOUND_TAG_HOLDER, Holder.of((CompoundTag) DialogSerializer.V1_21_6.getDirectCodec()
                .serialize(NbtConverter_v1_21_5.INSTANCE, dialog).get()));
        packet.send(BedrockProtocol.class);
    }

    static Dialog dialog(final UserConnection user, final String responseIdentifier,
                                    final DataDrivenScreenUi.Form form, final String closeLabel) {
        final Identifier response = Identifier.of(responseIdentifier);
        final CompoundTag exit = new CompoundTag();
        exit.putBoolean("exit", true);
        final MultiActionDialog dialog = new MultiActionDialog(TextUtil.stringToTextComponent(form.title()), true, false,
                AfterAction.WAIT_FOR_RESPONSE, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ActionButton(TextUtil.stringToTextComponent(closeLabel), InventoryPackets.DIALOG_BUTTON_WIDTH,
                        new CustomAllAction(response, exit)), 1);
        final var elements = form.elements();
        for (int index = 0; index < elements.size(); index++) {
            final String key = "e" + index;
            switch (elements.get(index)) {
                case DataDrivenScreenUi.Text text when !text.text().isEmpty() -> InventoryPackets.addTextToDialog(user, dialog, text.text());
                case DataDrivenScreenUi.Button button -> {
                    if (button.action() == null || button.disabled()) {
                        continue;
                    }
                    final CompoundTag additions = new CompoundTag();
                    additions.putInt("element", index);
                    dialog.getActions().add(new ActionButton(InventoryPackets.buttonLabel(button.label()),
                            button.tooltip().isEmpty() ? null : TextUtil.stringToTextComponent(button.tooltip()),
                            InventoryPackets.DIALOG_BUTTON_WIDTH, new CustomAllAction(response, additions)));
                }
                case DataDrivenScreenUi.Toggle toggle -> {
                    if (toggle.binding() == null || toggle.disabled()) {
                        InventoryPackets.addTextToDialog(user, dialog, toggle.label());
                    } else {
                        final BooleanInput input = new BooleanInput(TextUtil.stringToTextComponent(toggle.label()));
                        input.setInitial(toggle.value());
                        dialog.getInputs().add(new Input(key, input));
                    }
                    description(user, dialog, toggle.description());
                }
                case DataDrivenScreenUi.Slider slider -> {
                    if (slider.binding() == null || slider.disabled() || !(slider.max() > slider.min())) {
                        InventoryPackets.addTextToDialog(user, dialog, slider.label());
                    } else {
                        final float value = (float) Math.clamp(slider.value(), slider.min(), slider.max());
                        dialog.getInputs().add(new Input(key, new NumberRangeInput(TextUtil.stringToTextComponent(slider.label()),
                                new NumberRangeInput.Range((float) slider.min(), (float) slider.max(), value, (float) slider.step()))));
                    }
                    description(user, dialog, slider.description());
                }
                case DataDrivenScreenUi.Dropdown dropdown -> {
                    if (dropdown.binding() == null || dropdown.disabled() || dropdown.options().isEmpty()) {
                        InventoryPackets.addTextToDialog(user, dialog, dropdown.label());
                    } else {
                        final SingleOptionInput input = new SingleOptionInput(new ArrayList<>(),
                                TextUtil.stringToTextComponent(dropdown.label()));
                        for (int option = 0; option < dropdown.options().size(); option++) {
                            final DataDrivenScreenUi.Option entry = dropdown.options().get(option);
                            input.getOptions().add(new SingleOptionInput.Entry(String.valueOf(option),
                                    TextUtil.stringToTextComponent(entry.label()), entry.value() == dropdown.value()));
                        }
                        dialog.getInputs().add(new Input(key, input));
                    }
                    description(user, dialog, dropdown.description());
                }
                case DataDrivenScreenUi.TextField field -> {
                    if (field.binding() == null || field.disabled()) {
                        InventoryPackets.addTextToDialog(user, dialog, field.label());
                    } else {
                        final TextInput input = new TextInput(TextUtil.stringToTextComponent(field.label()));
                        input.setMaxLength(Math.max(5000, field.value().length()));
                        input.setInitial(field.value());
                        dialog.getInputs().add(new Input(key, input));
                    }
                    description(user, dialog, field.description());
                }
                case DataDrivenScreenUi.Divider _ when !dialog.getInputs().isEmpty() -> {
                    // Server forms draw a divider between inputs as an empty, unlabeled line.
                    final TextInput line = new TextInput(TextUtil.stringToTextComponent(""));
                    line.setLabelVisible(false);
                    line.setMaxLength(Integer.MAX_VALUE);
                    line.setMultiline(new TextInput.MultilineOptions(null, 1));
                    dialog.getInputs().add(new Input("dummy", line));
                }
                default -> {
                    // Empty text, a divider before any input and spacing have no Java dialog element.
                }
            }
        }
        // Java requires an action in a multi-action dialog. A form with only inputs submits them when it closes.
        return dialog.getActions().isEmpty() ? new NoticeDialog(dialog.getTitle(), true, false, AfterAction.WAIT_FOR_RESPONSE,
                dialog.getBody(), dialog.getInputs(), dialog.getExitAction()) : dialog;
    }

    private static void description(final UserConnection user, final MultiActionDialog dialog, final String description) {
        if (!description.isEmpty()) {
            InventoryPackets.addTextToDialog(user, dialog, description);
        }
    }

}
