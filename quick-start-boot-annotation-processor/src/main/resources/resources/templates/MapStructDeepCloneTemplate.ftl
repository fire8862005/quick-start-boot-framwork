package ${package};

import org.mapstruct.Mapper;
import org.mapstruct.control.DeepClone;
import org.mapstruct.control.MappingControl;
import org.mapstruct.factory.Mappers;

@Mapper(componentModel = "spring", mappingControl = DeepClone.class, uses = {})
public interface ${className}DeepCloneMapper {

${sourceClass} deepClone(${sourceClass} source);

}