/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import java.nio.charset.StandardCharsets;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonNull;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import net.raphimc.viabedrock.api.resourcepack.ui.FormText;
import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.model.ServerSettingsFormMessage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ByteArrayTag;
import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectPair;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.core.Identifier;
import com.viaversion.viaversion.libs.mcstructs.dialog.ActionButton;
import com.viaversion.viaversion.libs.mcstructs.dialog.AfterAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.Dialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.Input;
import com.viaversion.viaversion.libs.mcstructs.dialog.action.CustomAllAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.body.PlainMessageBody;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.MultiActionDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.NoticeDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.BooleanInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.NumberRangeInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.SingleOptionInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.TextInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.components.StringComponent;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;

import net.lenni0451.mcstructs_bedrock.forms.Form;
import net.lenni0451.mcstructs_bedrock.forms.elements.*;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import net.lenni0451.mcstructs_bedrock.forms.types.ActionForm;
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;
import net.lenni0451.mcstructs_bedrock.forms.types.ModalForm;
import net.lenni0451.mcstructs_bedrock.text.utils.BedrockTextUtils;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;

final class FormPackets {

    static final int DIALOG_BUTTON_WIDTH = 200;
    private static final int CUSTOM_INPUT_MAX_LENGTH = 100;
    private static final int DIALOG_FAKE_BUTTON_WIDTH = 300;
    private static final String DIALOG_FAKE_BUTTON_TEXT =
            "This is not actually a button, but has to be one because dialogs don't support adding"
                + " text only elements. Clicking it has the same effect as closing the dialog.";

    private FormPackets() {
    }

    static void handleModalFormRequest(final PacketWrapper wrapper) {
        final InventoryTracker inventoryTracker =
                wrapper.user().get(InventoryTracker.class);
        final FormRequest request = readRequest(wrapper);
        if (request == null) {
            wrapper.cancel();
            return;
        }
        final int id = request.id();
        final String data = request.data();

        final var entities = wrapper.user().get(EntityTracker.class);
        final var player = entities != null ? entities.getClientPlayer() : null;
        final boolean beforeScreen = player != null && player.isDimensionScreenPending();
        if (inventoryTracker.isFormBlocked() || player != null && (!player.isInitiallySpawned() || player.isLoadingDimension() && !beforeScreen)) {
            final PacketWrapper modalFormResponse =
                    PacketWrapper.create(
                            ServerboundBedrockPackets.MODAL_FORM_RESPONSE,
                            wrapper.user());
            modalFormResponse.write(BedrockTypes.UNSIGNED_VAR_INT, id); // id
            modalFormResponse.write(Types.BOOLEAN, false); // has response
            modalFormResponse.write(Types.BOOLEAN, true); // has cancel reason
            modalFormResponse.write(
                    Types.BYTE,
                    (byte) ModalFormCancelReason.UserBusy.getValue()); // cancel reason
            modalFormResponse.sendToServer(BedrockProtocol.class);
            wrapper.cancel();
            return;
        }

        final ResourcePackStorage resourcePackStorage = wrapper.user().get(ResourcePackStorage.class);
        // A failed parse still owns this ID until the player dismisses the error notice.
        final Form form = readForm(resourcePackStorage, data);
        if (form instanceof ActionForm actionForm) {
            // ActionForm does not propagate its translator to element labels.
            for (final FormElement element : actionForm.getElements()) {
                element.setTranslator(form.getTranslator());
            }
        }
        final UserConnection user = wrapper.user();
        final var current = IntObjectPair.of(id, form);
        inventoryTracker.setCurrentForm(current);
        if (beforeScreen) {
            // Reserve the ID for CloseForm, but do not cover the incoming terrain screen with a dialog.
            wrapper.cancel();
            return;
        }
        if (inventoryTracker.deferFormUntilExit(() -> {
            if (inventoryTracker.getCurrentForm() == current) {
                final var show = PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, user);
                writeForm(show, id, form);
                show.send(BedrockProtocol.class);
            }
        })) {
            wrapper.cancel();
            return;
        }
        writeForm(wrapper, id, form);
    }

    private static FormRequest readRequest(final PacketWrapper wrapper) {
        try {
            final int id = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            final String data = wrapper.read(BedrockTypes.STRING);
            return wrapper.read(Types.REMAINING_BYTES).length == 0 ? new FormRequest(id, data) : null;
        } catch (final InformativeException malformed) {
            return null;
        }
    }

    private static Form readForm(final ResourcePackStorage packs, final String data) {
        final Form form;
        try {
            form = MultiselectForm.parse(FormText.resolve(JsonParser.parseString(data).getAsJsonObject(),
                    packs.getTexts()::translate));
        } catch (final Exception invalid) {
            // A parser exception can include private form text. Keep it out of the log and the dialog.
            return null;
        }
        if (form instanceof CustomForm custom) {
            // Neither Java choice inputs nor Bedrock response indices can represent an empty selection.
            for (final FormElement element : custom.getElements()) {
                if (element instanceof DropdownFormElement dropdown && dropdown.getOptions().length == 0
                        || element instanceof StepSliderFormElement steps && steps.getSteps().length == 0) {
                    return null;
                }
                if (element instanceof SliderFormElement slider && (slider.getStep() <= 0 || !Float.isFinite(slider.getStep())
                        || !Float.isFinite(slider.getMin()) || !Float.isFinite(slider.getMax())
                        || slider.getMin() > slider.getMax() || !Float.isFinite(slider.getDefaultValue()))) {
                    return null;
                }
            }
        }
        if (form != null) {
            form.setTranslator(packs.getTexts()::translate);
        }
        return form;
    }

    private static void writeForm(final PacketWrapper wrapper, final int id, final Form form) {
        final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);
        final ResourcePackStorage resourcePackStorage = wrapper.user().get(ResourcePackStorage.class);
        if (form == null) {
            final var texts = resourcePackStorage.getTexts();
            final CompoundTag exit = new CompoundTag();
            exit.putBoolean("exit", true);
            final var action = new CustomAllAction(Identifier.of("viabedrock", "form/" + id), exit);
            final var notice = new NoticeDialog(TextUtil.stringToTextComponent(texts.get("serverUI.errorTitle")),
                    true, false, AfterAction.CLOSE, new ArrayList<>(), new ArrayList<>(),
                    new ActionButton(new StringComponent(texts.get("gui.ok")), DIALOG_BUTTON_WIDTH, action));
            addTextToDialog(wrapper.user(), notice, texts.translate("serverUI.errorDescription", "Expected a valid form object."));
            writeDialog(wrapper, notice);
            return;
        }
        final int context = ResourcePackStorage.nativeUiContext(wrapper.user(), NativeFormMessage.CHANNEL);
        final boolean nativeOnly = context != 0 && (form instanceof CustomForm || form instanceof ModalForm);
        final JsonObject formData = JsonParser.parseString(FormSerializer.serialize(form)).getAsJsonObject();
        final String formInputs = formData.toString();
        // The backend scene selects native or vanilla presentation; a confirmed frontend resolves the same form itself.
        final var scene = (form instanceof ActionForm || nativeOnly) && resourcePackStorage.isLoadedOnJavaClient()
                && (context != 0 || resourcePackStorage.getJsonUiProgram().customizes("ui/server_form.json"))
                ? resourcePackStorage.getServerFormUi().resolve(formData) : null;
        if (scene != null && context != 0 && formInputs.getBytes(StandardCharsets.UTF_8).length <= NativeFormMessage.MAX_PAYLOAD_BYTES) {
            wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
            wrapper.write(Types.STRING, NativeFormMessage.CHANNEL);
            wrapper.write(NativeFormMessage.TYPE, new NativeFormMessage(context, id, formInputs));
            inventoryTracker.setNativeForm(true);
            if (form instanceof ActionForm) {
                inventoryTracker.setCurrentFormTextLimits(ServerFormUi.actionTextLimits(scene));
            }
            return;
        }
        final var presentation = scene == null || nativeOnly ? null
                : ServerFormUi.presentation(scene);

        // An empty authored selection has no actions to project into a Java dialog.
        final Dialog dialog = createFormDialog(wrapper.user(), id, form,
                presentation != null && !presentation.buttons().isEmpty() ? presentation : null);

        writeDialog(wrapper, dialog);
    }

    private static void writeDialog(final PacketWrapper wrapper, final Dialog dialog) {
        wrapper.write(
                Types.TRUSTED_COMPOUND_TAG_HOLDER,
                Holder.of(
                        (CompoundTag)
                                DialogSerializer.V1_21_6
                                        .getDirectCodec()
                                        .serialize(
                                                NbtConverter_v1_21_5.INSTANCE, dialog)
                                        .get())); // dialog data
    }

    /**
     * Returns the JSON response for presented action-form text values, or null for a mismatched payload. An optional
     * {@code text_set} byte per value marks fields that never gained focus or text: native clients send those as
     * {@code null}, and every other field as its string, including an empty one.
     */
    static String actionTextResponse(final CompoundTag payload, final List<Integer> limits) {
        if (limits.isEmpty() || payload.contains("button_id") || payload.contains("exit")
                || !(payload.get("text_values") instanceof ListTag<?> values) || values.size() != limits.size()) {
            return null;
        }
        final byte[] set;
        if (payload.contains("text_set")) {
            if (!(payload.get("text_set") instanceof ByteArrayTag flags) || flags.getValue().length != values.size()) {
                return null;
            }
            set = flags.getValue();
        } else {
            set = null;
        }
        final JsonArray response = new JsonArray();
        for (int index = 0; index < values.size(); index++) {
            if (!(values.get(index) instanceof StringTag value) || value.getValue().length() > limits.get(index)) {
                return null;
            }
            if (set != null && set[index] != 1) {
                if (set[index] != 0 || !value.getValue().isEmpty()) {
                    return null;
                }
                response.add(JsonNull.INSTANCE);
            } else {
                response.add(value.getValue());
            }
        }
        return response.toString();
    }

    /**
     * Java dialog buttons draw one line, and a raw line break renders as a glyph. Bedrock form buttons show each line,
     * so servers often put a subtitle such as a player count on a second line. Join the lines with a space instead.
     */
    static TextComponent buttonLabel(final String text) {
        return TextUtil.stringToTextComponent(text.replaceAll("[ \\t]*(?:\\R[ \\t]*)+", " "));
    }

    static Dialog createFormDialog(final UserConnection user, final int id, final Form form,
            final ServerFormUi.Presentation presentation) {
        return createFormDialog(user, "form/" + id, form, presentation);
    }

    static Dialog createFormDialog(final UserConnection user, final String responsePath, final Form form,
            final ServerFormUi.Presentation presentation) {
        final ResourcePackStorage resourcePackStorage = user.get(ResourcePackStorage.class);
        final Identifier responseIdentifier = Identifier.of("viabedrock", responsePath);
        final CompoundTag exitButtonAdditions = new CompoundTag();
        exitButtonAdditions.putBoolean("exit", true);
        final ActionButton exitButton =
                new ActionButton(
                        new StringComponent(
                                resourcePackStorage.getTexts().get("gui.close")),
                        DIALOG_BUTTON_WIDTH,
                        new CustomAllAction(responseIdentifier, exitButtonAdditions));

        final Dialog dialog;
        if (form instanceof ModalForm modalForm) {
            final MultiActionDialog actionDialog =
                    new MultiActionDialog(
                            TextUtil.stringToTextComponent(form.getTitle()),
                            true,
                            false,
                            AfterAction.CLOSE,
                            new ArrayList<>(),
                            new ArrayList<>(),
                            new ArrayList<>(),
                            exitButton,
                            1);
            addTextToDialog(user, actionDialog, modalForm.getText());
            final CompoundTag button1Additions = new CompoundTag();
            button1Additions.putInt("button_id", 0);
            actionDialog
                    .getActions()
                    .add(
                            new ActionButton(
                                    buttonLabel(modalForm.getButton1()),
                                    DIALOG_BUTTON_WIDTH,
                                    new CustomAllAction(
                                            responseIdentifier, button1Additions)));
            final CompoundTag button2Additions = new CompoundTag();
            button2Additions.putInt("button_id", 1);
            actionDialog
                    .getActions()
                    .add(
                            new ActionButton(
                                    buttonLabel(modalForm.getButton2()),
                                    DIALOG_BUTTON_WIDTH,
                                    new CustomAllAction(
                                            responseIdentifier, button2Additions)));
            dialog = actionDialog;
        } else if (form instanceof ActionForm actionForm) {
            if (actionForm.getElements().length == 0) { // Text only form
                final NoticeDialog noticeDialog =
                        new NoticeDialog(
                                TextUtil.stringToTextComponent(presentation == null ? form.getTitle() : presentation.title()),
                                true,
                                false,
                                AfterAction.CLOSE,
                                new ArrayList<>(),
                                new ArrayList<>(),
                                exitButton);
                addTextToDialog(user, noticeDialog, actionForm.getText());
                dialog = noticeDialog;
            } else {
                final MultiActionDialog actionDialog =
                        new MultiActionDialog(
                                TextUtil.stringToTextComponent(presentation == null ? form.getTitle() : presentation.title()),
                                true,
                                false,
                                AfterAction.CLOSE,
                                new ArrayList<>(),
                                new ArrayList<>(),
                                new ArrayList<>(),
                                exitButton,
                                1);
                addTextToDialog(user, actionDialog, presentation == null ? actionForm.getText() : presentation.content());
                int buttonIndex = 0;
                for (int elementIndex = 0;
                        elementIndex < actionForm.getElements().length;
                        elementIndex++) {
                    final FormElement element = actionForm.getElements()[elementIndex];
                    if (element instanceof ButtonFormElement button) {
                        final int sourceIndex = buttonIndex++;
                        if (presentation != null && !presentation.buttons().containsKey(sourceIndex)) {
                            continue;
                        }
                        final CompoundTag buttonAdditions = new CompoundTag();
                        buttonAdditions.putInt("button_id", sourceIndex);
                        actionDialog
                                .getActions()
                                .add(
                                        new ActionButton(
                                                buttonLabel(presentation == null || presentation.buttons().get(sourceIndex).isBlank()
                                                                ? button.getText() : presentation.buttons().get(sourceIndex)),
                                                DIALOG_BUTTON_WIDTH,
                                                new CustomAllAction(
                                                        responseIdentifier,
                                                        buttonAdditions)));
                    } else if (element instanceof HeaderFormElement header) {
                        actionDialog
                                .getActions()
                                .add(
                                        new ActionButton(
                                                buttonLabel(header.getText()),
                                                new StringComponent(
                                                        DIALOG_FAKE_BUTTON_TEXT),
                                                DIALOG_FAKE_BUTTON_WIDTH,
                                                exitButton.getAction()));
                    } else if (element instanceof LabelFormElement label) {
                        actionDialog
                                .getActions()
                                .add(
                                        new ActionButton(
                                                buttonLabel(label.getText()),
                                                new StringComponent(
                                                        DIALOG_FAKE_BUTTON_TEXT),
                                                DIALOG_FAKE_BUTTON_WIDTH,
                                                exitButton.getAction()));
                    } else if (element instanceof DividerFormElement) {
                        // No op
                    } else {
                        throw new IllegalArgumentException(
                                "Unhandled form element type: "
                                        + element.getClass().getSimpleName());
                    }
                }
                dialog = actionDialog;
            }
        } else if (form instanceof CustomForm customForm) {
            final MultiActionDialog actionDialog =
                    new MultiActionDialog(
                            TextUtil.stringToTextComponent(form.getTitle()),
                            true,
                            false,
                            AfterAction.CLOSE,
                            new ArrayList<>(),
                            new ArrayList<>(),
                            new ArrayList<>(),
                            exitButton,
                            1);
            for (int elementIndex = 0;
                    elementIndex < customForm.getElements().length;
                    elementIndex++) {
                final FormElement element = customForm.getElements()[elementIndex];
                final String inputKey = String.valueOf(elementIndex);
                if (element instanceof CheckboxFormElement checkbox) {
                    final BooleanInput booleanInput =
                            new BooleanInput(
                                    TextUtil.stringToTextComponent(checkbox.getText()));
                    booleanInput.setInitial(checkbox.getDefaultValue());
                    actionDialog.getInputs().add(new Input(inputKey, booleanInput));
                } else if (element instanceof DropdownFormElement dropdown) {
                    final SingleOptionInput singleOptionInput =
                            new SingleOptionInput(
                                    new ArrayList<>(dropdown.getOptions().length),
                                    TextUtil.stringToTextComponent(dropdown.getText()));
                    for (int dropdownIndex = 0;
                            dropdownIndex < dropdown.getOptions().length;
                            dropdownIndex++) {
                        final String option = dropdown.getOptions()[dropdownIndex];
                        singleOptionInput
                                .getOptions()
                                .add(
                                        new SingleOptionInput.Entry(
                                                String.valueOf(dropdownIndex),
                                                TextUtil.stringToTextComponent(option),
                                                dropdownIndex
                                                        == dropdown
                                                                .getDefaultOption()));
                    }
                    actionDialog
                            .getInputs()
                            .add(new Input(inputKey, singleOptionInput));
                } else if (element instanceof SliderFormElement slider) {
                    final NumberRangeInput numberRangeInput =
                            new NumberRangeInput(
                                    TextUtil.stringToTextComponent(slider.getText()),
                                    new NumberRangeInput.Range(
                                            slider.getMin(),
                                            slider.getMax(),
                                            slider.getDefaultValue(),
                                            slider.getStep()));
                    actionDialog.getInputs().add(new Input(inputKey, numberRangeInput));
                } else if (element instanceof StepSliderFormElement stepSlider) {
                    final SingleOptionInput singleOptionInput =
                            new SingleOptionInput(
                                    new ArrayList<>(stepSlider.getSteps().length),
                                    TextUtil.stringToTextComponent(
                                            stepSlider.getText()));
                    for (int stepIndex = 0;
                            stepIndex < stepSlider.getSteps().length;
                            stepIndex++) {
                        final String step = stepSlider.getSteps()[stepIndex];
                        final String stepKey = String.valueOf(stepIndex);
                        singleOptionInput
                                .getOptions()
                                .add(
                                        new SingleOptionInput.Entry(
                                                stepKey,
                                                TextUtil.stringToTextComponent(step),
                                                stepIndex
                                                        == stepSlider
                                                                .getDefaultStep()));
                    }
                    actionDialog
                            .getInputs()
                            .add(new Input(inputKey, singleOptionInput));
                } else if (element instanceof TextFieldFormElement textField) {
                    final TextInput textInput =
                            new TextInput(
                                    TextUtil.stringToTextComponent(
                                            textField.getText()));
                    textInput.setMaxLength(CUSTOM_INPUT_MAX_LENGTH);
                    textInput.setInitial(textField.getDefaultValue());
                    actionDialog.getInputs().add(new Input(inputKey, textInput));
                } else if (element instanceof HeaderFormElement header) {
                    addTextToDialog(user, actionDialog, header.getText());
                } else if (element instanceof LabelFormElement label) {
                    addTextToDialog(user, actionDialog, label.getText());
                } else if (element instanceof DividerFormElement) {
                    if (user
                            .getProtocolInfo()
                            .protocolVersion()
                            .newerThanOrEqualTo(ProtocolVersion.v1_21_6)) {
                        final TextInput textInput =
                                new TextInput(new StringComponent());
                        textInput.setLabelVisible(false);
                        textInput.setMaxLength(Integer.MAX_VALUE);
                        textInput.setMultiline(new TextInput.MultilineOptions(null, 1));
                        actionDialog.getInputs().add(new Input("dummy", textInput));
                    }
                } else {
                    throw new IllegalArgumentException(
                            "Unhandled form element type: "
                                    + element.getClass().getSimpleName());
                }
            }
            actionDialog
                    .getActions()
                    .add(
                            new ActionButton(
                                    TextUtil.stringToTextComponent(
                                            resourcePackStorage
                                                    .getTexts()
                                                    .get("gui.submit")),
                                    DIALOG_BUTTON_WIDTH,
                                    new CustomAllAction(responseIdentifier, null)));
            dialog = actionDialog;
        } else {
            throw new IllegalArgumentException(
                    "Unhandled form type: " + form.getClass().getSimpleName());
        }
        return dialog;
    }

    static void addTextToDialog(
            final UserConnection userConnection, final Dialog dialog, final String text) {
        if (dialog.getInputs().isEmpty()) {
            // Java pads each body message like a paragraph, but Bedrock spaces a line break like wrapped text.
            // One message keeps that spacing, and Java breaks its lines at each newline.
            dialog.getBody().add(new PlainMessageBody(TextUtil.stringToTextComponent(text)));
        } else {
            if (userConnection
                    .getProtocolInfo()
                    .protocolVersion()
                    .newerThanOrEqualTo(ProtocolVersion.v1_21_6)) {
                for (String line : BedrockTextUtils.split(text, "\n")) {
                    final TextInput textInput = new TextInput(TextUtil.stringToTextComponent(line));
                    textInput.setMaxLength(Integer.MAX_VALUE);
                    textInput.setMultiline(new TextInput.MultilineOptions(null, 1));
                    dialog.getInputs().add(new Input("dummy", textInput));
                }
            } else { // VB compatibility
                dialog.getInputs()
                        .add(
                                new Input(
                                        "dummy",
                                        new BooleanInput(TextUtil.stringToTextComponent(text))));
            }
        }
    }

    /**
     * The native settings screen shows a server settings response only while it waits for one, and only as a custom
     * form. A frontend without a confirmed UI program still receives the form and asks for the ordinary controls.
     */
    static void handleServerSettingsResponse(final PacketWrapper wrapper) {
        final FormRequest request = readRequest(wrapper);
        if (request == null) {
            wrapper.cancel();
            return;
        }
        final int id = request.id();
        final String data = request.data();
        final ServerSettingsFormStorage settings = wrapper.user().get(ServerSettingsFormStorage.class);
        final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
        if (settings == null || channels == null || !channels.hasChannel(ServerSettingsFormMessage.CHANNEL)) {
            wrapper.cancel();
            return;
        }
        final ResourcePackStorage resourcePackStorage = wrapper.user().get(ResourcePackStorage.class);
        final Form form = readForm(resourcePackStorage, data);
        if (!(form instanceof CustomForm customForm)) {
            wrapper.cancel();
            return;
        }
        final String formInputs = FormSerializer.serialize(form);
        if (formInputs.getBytes(StandardCharsets.UTF_8).length > NativeFormMessage.MAX_PAYLOAD_BYTES
                || !settings.receive(id, customForm)) {
            wrapper.cancel();
            return;
        }
        wrapper.write(Types.STRING, ServerSettingsFormMessage.CHANNEL);
        wrapper.write(ServerSettingsFormMessage.TYPE, new ServerSettingsFormMessage(
                resourcePackStorage.getUiContextGeneration(), id, formInputs));
    }

    /**
     * Translates the frontend's settings screen lifetime. Opening it requests the server settings form. Leaving the
     * form submits its values, as leaving the native settings screen does. Closing the settings screen without opening
     * the form discards its preview without sending a ModalFormResponse.
     */
    static boolean handleServerSettingsClick(final PacketWrapper wrapper, final String id, final CompoundTag payload) {
        if (!id.equals(ServerSettingsFormMessage.REQUEST_IDENTIFIER) && !id.startsWith(ServerSettingsFormMessage.RESPONSE_PREFIX)) {
            return false;
        }
        wrapper.cancel();
        ServerSettingsFormStorage settings = wrapper.user().get(ServerSettingsFormStorage.class);
        if (settings == null) {
            settings = new ServerSettingsFormStorage();
            wrapper.user().put(settings);
        }
        if (id.equals(ServerSettingsFormMessage.REQUEST_IDENTIFIER)) {
            settings.open();
            PacketWrapper.create(ServerboundBedrockPackets.SERVER_SETTINGS_REQUEST, wrapper.user()).sendToServer(BedrockProtocol.class);
            return true;
        }
        if (id.equals(ServerSettingsFormMessage.DISMISS_IDENTIFIER)) {
            settings.close();
            return true;
        }
        final int formId;
        try {
            formId = Integer.parseInt(id.substring(ServerSettingsFormMessage.RESPONSE_PREFIX.length()));
        } catch (final NumberFormatException invalid) {
            return true;
        }
        final CustomForm form = settings.form(formId);
        if (form == null || payload == null) {
            return true;
        }
        if (payload.getBoolean("fallback", false)) {
            final Dialog dialog = createFormDialog(wrapper.user(), "server_settings/" + formId, form, null);
            final PacketWrapper show = PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, wrapper.user());
            show.write(Types.TRUSTED_COMPOUND_TAG_HOLDER, Holder.of((CompoundTag) DialogSerializer.V1_21_6
                    .getDirectCodec().serialize(NbtConverter_v1_21_5.INSTANCE, dialog).get()));
            show.send(BedrockProtocol.class);
            return true;
        }
        settings.close();
        if (payload.getBoolean("closed", false) || !applyCustomInputs(form, payload)) {
            sendFormCancel(wrapper.user(), formId);
            return true;
        }
        final PacketWrapper response = PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, wrapper.user());
        response.write(BedrockTypes.UNSIGNED_VAR_INT, formId); // id
        response.write(Types.BOOLEAN, true); // has response
        response.write(BedrockTypes.STRING, formResponse(form) + '\n'); // response
        response.write(Types.BOOLEAN, false); // has cancel reason
        response.sendToServer(BedrockProtocol.class);
        return true;
    }

    private static void sendFormCancel(final UserConnection user, final int formId) {
        final PacketWrapper response = PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, user);
        response.write(BedrockTypes.UNSIGNED_VAR_INT, formId); // id
        response.write(Types.BOOLEAN, false); // has response
        response.write(Types.BOOLEAN, true); // has cancel reason
        response.write(Types.BYTE, (byte) ModalFormCancelReason.UserClosed.getValue()); // cancel reason
        response.sendToServer(BedrockProtocol.class);
    }

    /** Treat a malformed submission like a dismissed form. Never infer the first button from an absent choice. */
    static String modalResponse(final Form form, final CompoundTag payload, final List<Integer> textLimits) {
        if (payload == null || payload.getBoolean("exit", false)) {
            return null;
        }
        if (form instanceof ActionForm && payload.contains("text_values")) {
            return actionTextResponse(payload, textLimits);
        }
        if (form instanceof CustomForm custom) {
            return applyCustomInputs(custom, payload) ? formResponse(custom) : null;
        }
        if (!(payload.get("button_id") instanceof IntTag selected) || selected.asInt() < 0) {
            return null;
        }
        final int index = selected.asInt();
        if (form instanceof ModalForm modal) {
            if (index > 1) {
                return null;
            }
            modal.setClickedButton(index);
        } else if (form instanceof ActionForm action) {
            int buttons = 0;
            for (FormElement element : action.getElements()) {
                if (element instanceof ButtonFormElement) {
                    buttons++;
                }
            }
            if (index >= buttons) {
                return null;
            }
            action.setClickedButton(index);
        } else {
            return null;
        }
        return formResponse(form);
    }

    private static boolean applyCustomInputs(final CustomForm customForm, final CompoundTag payload) {
        final FormElement[] elements = customForm.getElements();
        for (int i = 0; i < elements.length; i++) {
            final String key = String.valueOf(i);
            if (!payload.contains(key)) {
                continue;
            }
            final FormElement element = elements[i];
            if (element instanceof CheckboxFormElement checkbox) {
                if (!(payload.get(key) instanceof ByteTag)) {
                    return false;
                }
                checkbox.setChecked(payload.getBoolean(key));
            } else if (element instanceof DropdownFormElement dropdown) {
                final int choice = optionIndex(payload, key);
                if (choice < 0 || choice >= dropdown.getOptions().length) {
                    return false;
                }
                dropdown.setSelected(choice);
            } else if (element instanceof SliderFormElement slider) {
                if (!(payload.get(key) instanceof NumberTag number)) {
                    return false;
                }
                final float value = number.asFloat();
                if (!Float.isFinite(value) || value < slider.getMin() || value > slider.getMax()) {
                    return false;
                }
                slider.setCurrent(value);
            } else if (element instanceof StepSliderFormElement stepSlider) {
                final int choice = optionIndex(payload, key);
                if (choice < 0 || choice >= stepSlider.getSteps().length) {
                    return false;
                }
                stepSlider.setSelected(choice);
            } else if (element instanceof TextFieldFormElement textField) {
                if (!(payload.get(key) instanceof StringTag text) || text.getValue().length() > CUSTOM_INPUT_MAX_LENGTH) {
                    return false;
                }
                textField.setValue(text.getValue());
            }
        }
        return true;
    }

    private static int optionIndex(final CompoundTag payload, final String key) {
        if (!(payload.get(key) instanceof StringTag choice)) {
            return -1;
        }
        try {
            return Integer.parseInt(choice.getValue());
        } catch (final NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Native clients write a whole-number slider value without a fraction, such as {@code 6}. The forms library
     * serializes the Java float as {@code 6.0}, which servers that compare or parse the raw value can reject.
     */
    static String formResponse(final Form form) {
        if (!(form instanceof CustomForm customForm)) {
            return form.serializeResponse();
        }
        final JsonArray response = JsonParser.parseString(form.serializeResponse()).getAsJsonArray();
        final FormElement[] elements = customForm.getElements();
        for (int index = 0; index < elements.length && index < response.size(); index++) {
            if (elements[index] instanceof SliderFormElement slider) {
                final float value = slider.getCurrent();
                if (value == Math.rint(value) && Math.abs(value) < (1L << 53)) {
                    response.set(index, new JsonPrimitive((long) value));
                }
            }
        }
        return form instanceof MultiselectForm multi ? multi.combine(response).toString() : response.toString();
    }

    private record FormRequest(int id, String data) {
    }

}
