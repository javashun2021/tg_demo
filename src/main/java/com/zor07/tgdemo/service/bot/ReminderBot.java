package com.zor07.tgdemo.service.bot;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zor07.tgdemo.entity.Client;
import com.zor07.tgdemo.enums.RegistrationState;
import com.zor07.tgdemo.service.bot.model.ReminderData;
import com.zor07.tgdemo.service.ClientService;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ReminderBot implements LongPollingSingleThreadUpdateConsumer {

    private static final AtomicLong REMINDER_ID = new AtomicLong(0L);
    private final TelegramClient telegramClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<Long, String> reminders = new HashMap<>();
    private final ClientService clientService;


    public ReminderBot(TelegramClient telegramClient,
                       ClientService clientService) {
        this.telegramClient = telegramClient;
        this.clientService = clientService;
    }

    @Override
    public void consume(Update update) {
        if (update.hasMessage() && update.getMessage().hasText()) {
            String messageText = update.getMessage().getText();
            long chatId = update.getMessage().getChatId();
            SendMessage message;

            Optional<Client> clientOptional = clientService.getByChatId(chatId);
            if (clientOptional.isPresent()) {
                Client client = clientOptional.get();
                RegistrationState registrationState = RegistrationState.valueOf(client.getRegistrationState());
                switch (registrationState) {
                    case ASK_NAME: {
                        String name = messageText;
                        client.setName(name);
                        client.setRegistrationState(RegistrationState.ASK_BIRTHDATE.name());
                        message = createTextMessage(
                                "很高兴认识你！请输入出生日期，格式为 DD.MM.YYYY",
                                chatId
                        );
                        break;
                    }
                    case ASK_BIRTHDATE: {
                        String dateString = messageText;
                        try {
                            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy");
                            LocalDate birthDate = LocalDate.parse(dateString, formatter);
                            client.setBirthday(birthDate);
                            client.setRegistrationState(RegistrationState.ASK_EMAIL.name());
                            message = createTextMessage(
                                    "太棒了！只剩下输入你的邮箱了 😉", chatId
                            );
                        } catch (DateTimeParseException e) {
                            message = createTextMessage(
                                    "哇……这看起来不像日期……请按 DD.MM.YYYY 格式再试一次", chatId
                            );
                        }
                        break;
                    }
                    case ASK_EMAIL: {
                        String email = messageText;
                        if (isValidEmail(email)) {
                            client.setEmail(email);
                            client.setRegistrationState(RegistrationState.REGISTERED.name());
                            message = createTextMessage(
                                    "好了！现在我们认识了，如果需要提醒什么——随时告诉我，小可爱 😉", chatId
                            );
                        } else {
                            message = createTextMessage(
                                    "你输入的看起来不像邮箱 😅，再试一次吧……", chatId
                            );
                        }
                        break;

                    }
                    case REGISTERED: {
                        if ("/start".equals(messageText)) {
                            message = createTextMessage(
                                    "你好！我会帮你记住重要的事情。只需告诉我你需要提醒什么。", chatId
                            );

                        } else {
                            Long id = nextReminderId();
                            reminders.put(id, messageText);
                            message = SendMessage // Создаем объект сообщения
                                    .builder()
                                    .chatId(chatId)
                                    .text("多久后提醒？")
                                    .replyMarkup(InlineKeyboardMarkup.builder()
                                            .keyboardRow(new InlineKeyboardRow(
                                                    reminderButton(10, id),
                                                    reminderButton(20, id),
                                                    reminderButton(30, id)
                                            ))
                                            .build())
                                    .build();
                        }
                        break;
                    }
                    default: {
                        message = createTextMessage("出现了一些错误，请尝试重启机器人", chatId);
                    }
                }
                if (registrationState != RegistrationState.REGISTERED) {
                    clientService.save(client);
                }

            } else {
                Client client = new Client();
                client.setChatId(chatId);
                client.setRegistrationState(RegistrationState.ASK_NAME.name());
                clientService.save(client);
                message = createTextMessage("让我们认识一下，我是机器人，你叫什么名字？", chatId);
            }

            try {
                telegramClient.execute(message); // Отправляем сообщение через ТГ-клиента
            } catch (TelegramApiException e) {
                e.printStackTrace();
            }
        } else if (update.hasCallbackQuery()) {
            long chatId = update.getCallbackQuery().getMessage().getChatId();
            String callbackData = update.getCallbackQuery().getData();
            ReminderData reminderData = jsonToReminder(callbackData);
            String reminderText = reminders.get(reminderData.getId());

            Timer timer = new Timer();
            timer.schedule(new TimerTask() {
                @Override
                public void run() {
                    SendMessage reminderMessage = createTextMessage(
                            String.format("提醒你：%s", reminderText),
                            chatId
                    );
                    try {
                        telegramClient.execute(reminderMessage);
                    } catch (TelegramApiException e) {
                        e.printStackTrace();
                    }
                }
            }, reminderData.getSec() * 1000L);
        }
    }

    private boolean isValidEmail(String email) {
        String emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$";
        Pattern pattern = Pattern.compile(emailRegex);
        Matcher matcher = pattern.matcher(email);
        return matcher.matches();
    }

    private SendMessage createTextMessage(String text, Long chatId) {
        return SendMessage // Создаем объект сообщения
                .builder()
                .chatId(chatId)
                .text(text)
                .build();
    }

    private Long nextReminderId() {
        return REMINDER_ID.incrementAndGet();
    }

    private ReminderData jsonToReminder(String json) {
        try {
            return objectMapper.readValue(json, ReminderData.class);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private String reminderToJson(ReminderData reminderData) {
        try {
            return objectMapper.writeValueAsString(reminderData);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private InlineKeyboardButton reminderButton(Integer seconds, Long id) {
        String data = reminderToJson(new ReminderData(seconds, id));
        return InlineKeyboardButton
                .builder()
                .text(String.format("%s 秒", seconds))
                .callbackData(data)
                .build();
    }
}
