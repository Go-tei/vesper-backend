package cl.vesper.contact;

import java.util.List;

import cl.vesper.exception.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ContactService {
    private final ContactRepository messages;

    ContactService(ContactRepository messages) {
        this.messages = messages;
    }

    @Transactional
    ContactReceipt submit(ContactRequest request) {
        return messages.save(new ContactMessage(request)).receipt();
    }

    @Transactional(readOnly = true)
    List<ContactView> list() {
        return messages.findAllByOrderByCreatedAtDescIdDesc().stream().map(ContactMessage::view).toList();
    }

    @Transactional
    ContactView updateStatus(long id, ContactStatus status) {
        ContactMessage message = messages.findById(id)
                .orElseThrow(() -> ApiException.notFound("Consulta no encontrada."));
        message.updateStatus(status);
        return message.view();
    }
}
