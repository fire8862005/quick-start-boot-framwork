package quick.start.boot.core.struct;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Getter
@EqualsAndHashCode(callSuper = false)
@ToString
public abstract class BaseEntity<E extends BaseEntity<E>> {

    private static final long serialVersionUID = 1L;

    /** 记录唯一编号 */
    private Long id;

    public E setId(Long id) {
        this.id = id;
        return (E) this;
    }

}