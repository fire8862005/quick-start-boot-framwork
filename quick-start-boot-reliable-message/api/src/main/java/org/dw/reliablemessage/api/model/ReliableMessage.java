package org.dw.reliablemessage.api.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

/**
 * 可靠消息对象。
 *
 * @param <T> 业务载荷类型
 */
public class ReliableMessage<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String topic;
    private String type;
    private String subtype;
    private ReliableMessageStatus status;
    private String digest;
    private String businessDigest;
    private ReliableMessageHeader header;
    private ReliableMessageBody<T> body;

    public ReliableMessage() {
    }

    public ReliableMessage(String topic, String type, String subtype, ReliableMessageStatus status,
                           String digest, String businessDigest, ReliableMessageHeader header,
                           ReliableMessageBody<T> body) {
        this.topic = topic;
        this.type = type;
        this.subtype = subtype;
        this.status = status;
        this.digest = digest;
        this.businessDigest = businessDigest;
        this.header = header;
        this.body = body;
    }

    public static <T> ReliableMessage<T> of(String topic, String type, String subtype, String messageKey, T payload) {
        ReliableMessage<T> message = new ReliableMessage<>();
        message.setTopic(topic);
        message.setType(type);
        message.setSubtype(subtype);
        message.setStatus(ReliableMessageStatus.READY);
        message.setBody(new ReliableMessageBody<>(messageKey, payload));
        return message;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getSubtype() {
        return subtype;
    }

    public void setSubtype(String subtype) {
        this.subtype = subtype;
    }

    public ReliableMessageStatus getStatus() {
        return status;
    }

    public void setStatus(ReliableMessageStatus status) {
        this.status = status;
    }

    public String getDigest() {
        return digest;
    }

    public void setDigest(String digest) {
        this.digest = digest;
    }

    public String getBusinessDigest() {
        return businessDigest;
    }

    public void setBusinessDigest(String businessDigest) {
        this.businessDigest = businessDigest;
    }

    public ReliableMessageHeader getHeader() {
        return header;
    }

    public void setHeader(ReliableMessageHeader header) {
        this.header = header;
    }

    public ReliableMessageBody<T> getBody() {
        return body;
    }

    public void setBody(ReliableMessageBody<T> body) {
        this.body = body;
    }

    public String getMessageKey() {
        return body == null ? null : body.messageKey();
    }

    public T getPayload() {
        return body == null ? null : body.payload();
    }

    public static <T> ReliableMessage<T> statusChangedTo(ReliableMessage<T> source, ReliableMessageStatus newStatus) {
        return new ReliableMessage<>(
                source.topic,
                source.type,
                source.subtype,
                newStatus,
                source.digest,
                source.businessDigest,
                source.header,
                source.body
        );
    }

    public static <T> ReliableMessage<T> digestChangedTo(ReliableMessage<T> source, String newDigest) {
        return new ReliableMessage<>(
                source.topic,
                source.type,
                source.subtype,
                source.status,
                newDigest,
                source.businessDigest,
                source.header,
                source.body
        );
    }

    public static <T> ReliableMessage<T> headerChangedTo(ReliableMessage<T> source, ReliableMessageHeader newHeader) {
        return new ReliableMessage<>(
                source.topic,
                source.type,
                source.subtype,
                source.status,
                source.digest,
                source.businessDigest,
                newHeader,
                source.body
        );
    }

    public static <T> ReliableMessage<T> bodyChangedTo(ReliableMessage<T> source, ReliableMessageBody<T> newBody) {
        return new ReliableMessage<>(
                source.topic,
                source.type,
                source.subtype,
                source.status,
                source.digest,
                source.businessDigest,
                source.header,
                newBody
        );
    }

    @Override
    public String toString() {
        return "ReliableMessage{" +
                "topic='" + topic + '\'' +
                ", type='" + type + '\'' +
                ", subtype='" + subtype + '\'' +
                ", status=" + status +
                ", digest='" + digest + '\'' +
                ", businessDigest='" + businessDigest + '\'' +
                ", header=" + header +
                ", body=" + body +
                '}';
    }

    @Override
    public int hashCode() {
        return Objects.hash(topic, type, subtype, status, digest, businessDigest, header, body);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ReliableMessage<?> other)) {
            return false;
        }
        return Objects.equals(topic, other.topic)
                && Objects.equals(type, other.type)
                && Objects.equals(subtype, other.subtype)
                && status == other.status
                && Objects.equals(digest, other.digest)
                && Objects.equals(businessDigest, other.businessDigest)
                && Objects.equals(header, other.header)
                && Objects.equals(body, other.body);
    }
}
