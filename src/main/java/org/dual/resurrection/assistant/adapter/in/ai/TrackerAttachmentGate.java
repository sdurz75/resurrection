package org.dual.resurrection.assistant.adapter.in.ai;

import com.trenolab.hexa.ai.chat.domain.ChatAttachmentException;
import com.trenolab.hexa.ai.chat.port.in.IChatAttachmentGate;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.storage.domain.StorageException;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import com.trenolab.hexa.core.storage.port.in.IImageStorageService;
import org.springframework.stereotype.Component;

/**
 * Quali allegati entrano nella chat: le immagini che lo storage sa salvare (gli stessi controlli di tipo e dimensione di un upload). Una foto HEIC del telefono
 * e' rifiutata con un messaggio chiaro: il telefono la deve mandare come JPEG.
 */
@Component
class TrackerAttachmentGate implements IChatAttachmentGate {

    private final IImageStorageService storage;
    private final Messages messages;

    TrackerAttachmentGate(IImageStorageService storage, Messages messages) {
        this.storage = storage;
        this.messages = messages;
    }

    @Override
    public UploadedFile admit(UploadedFile upload) {
        try {
            storage.inspectUpload(upload);
            return upload;
        } catch (StorageException e) {
            throw new ChatAttachmentException(messages.get("chat.attachment.rejected", upload.originalFilename()));
        }
    }
}
