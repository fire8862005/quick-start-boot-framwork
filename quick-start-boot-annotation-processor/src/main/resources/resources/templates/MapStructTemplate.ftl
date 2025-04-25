package ${package};

import org.mapstruct.Mapper;
import org.mapstruct.control.DeepClone;
import org.mapstruct.control.MappingControl;
import org.mapstruct.factory.Mappers;

@Mapper(componentModel = "spring", uses = {})
public interface ${className}Mapper {

${targetClass} convertTo${targetClass}(${sourceClass} source);
}