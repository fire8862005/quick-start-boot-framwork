package quick.start.boot.core.struct;

import java.io.Serial;
import java.io.Serializable;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@EqualsAndHashCode
@ToString
public abstract class BaseDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

}