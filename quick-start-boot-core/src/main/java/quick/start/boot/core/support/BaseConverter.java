package quick.start.boot.core.support;


import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import quick.start.boot.core.struct.BaseDTO;
import quick.start.boot.core.struct.BaseEntity;
import quick.start.boot.core.struct.BaseVO;
import quick.start.boot.core.utils.ObjectUtil;

public interface BaseConverter<E extends BaseEntity<E>, D extends BaseDTO, V extends BaseVO> {

    /**
     * 克隆实体对象
     *
     * @param entity 需要克隆的实体对象
     * @return 返回克隆后的实体对象
     */
    E cloneEntity( E entity);

    /**
     * 将实体对象转换为数据传输对象
     *
     * @param entity 实体对象
     * @return 返回数据传输对象
     */
    D entityToDto( E entity);

    /**
     * 克隆数据传输对象
     *
     * @param dto 需要克隆的数据传输对象
     * @return 返回克隆后的数据传输对象
     */
    D cloneDto( D dto);

    /**
     * 将数据传输对象转换为实体对象
     *
     * @param dto 数据传输对象
     * @return 返回实体对象
     */
    E dtoToEntity( D dto);

    /**
     * 将数据传输对象转换为VO对象
     *
     * @param dto 数据传输对象
     * @return 返回实体对象
     */
    V dtoToVO( D dto);
    /**
     * 根据数据传输对象更新实体对象，更新时会忽略id属性
     *
     * @param dto 数据传输对象
     * @param entity 需要更新实体对象
     */
    @Mapping(target = "id", ignore = true)
    void updateEntityFromDto( D dto, @MappingTarget E entity);

    default E mergeNoNullVal(E origin, E _new) {
        return ObjectUtil.mergeNoNullVal(origin, _new);
    }
}