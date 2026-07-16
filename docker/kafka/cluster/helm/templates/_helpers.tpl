{{- define "quick-kafka.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "quick-kafka.fullname" -}}
{{- printf "%s-%s" .Release.Name (include "quick-kafka.name" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "quick-kafka.labels" -}}
app.kubernetes.io/name: {{ include "quick-kafka.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end -}}
